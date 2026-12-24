// Joins a running server as every rank with a real network client and checks what that rank gets:
//   1. tab-complete shows exactly the rank's lists from core/src/main/resources/commands.yml, plus VetoCore's own
//      commands the rank has the permission for. Nothing else, and nothing missing
//   2. hidden commands don't run either, and a hacked client can't ask for their arguments
//   3. the commands players are told to use don't answer "no permission"
//
//   npm install --prefix ~/bots --no-save minecraft-protocol
//   NODE_PATH=~/bots/node_modules node infra/setup/perms-test.cjs
//
// Same rules as login-test.cjs: run it BEFORE players join. It turns the whitelist off for about two minutes and
// leaves one test account (VetoPerm_xxxx) behind, without a rank.
const mc = require("minecraft-protocol");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs");
const path = require("node:path");

const REPO = path.join(__dirname, "..", "..");
const CONSOLE = path.join(__dirname, "..", "server", "console.sh");
const typeInConsole = (command) => execFileSync("bash", [CONSOLE, command], { encoding: "utf8", env: { ...process.env, WAIT: "0.5" } });
const NAME = `VetoPerm_${Math.floor(1000 + Math.random() * 9000)}`;
const PASSWORD = `Test-${Math.random().toString(36).slice(2, 12)}`;
const sleep = (ms) => new Promise((done) => setTimeout(done, ms));

// Rank -> its lists in commands.yml, on top of "player".
const STAFF = { helper: ["helper"], trialmod: ["helper", "trialmod"], mod: ["helper", "trialmod", "mod"] };
STAFF.srmod = [...STAFF.mod, "srmod"];
STAFF.admin = [...STAFF.srmod, "admin"];
STAFF.headmanager = STAFF.admin;
STAFF.dev = ["dev"];
STAFF.builder = ["builder"];
const NO_POWERS = ["settler", "explorer", "veteran", "legend", "founder", "creator", "booster", "ambassador", "mayor", "jrmedia", "media", "srmedia"];
// Playtime perks: in the player list, but shown only from this rank on.
const PERKS = { hat: "settler", workbench: "explorer", enderchest: "veteran", anvil: "legend", ptime: "legend" };
const PLAYTIME = ["settler", "explorer", "veteran", "legend"];
// Our own Skript commands for everyone (infra/skript/veto). Named one by one on purpose: commands.yml lets all Skript
// commands through, so this is what catches a staff or console command that forgot its permission.
const SKRIPT = new Set(["rules", "serverrules", "wave", "dance", "cheer", "sleigh"]);
// Paid plugin, so it's not on the CI server.
const MAY_BE_MISSING = new Set(["vulcan"]);

/** commands.yml: "list:" lines and "  - command" lines. */
function readLists() {
  const lists = {};
  let current;
  for (const line of fs.readFileSync(path.join(REPO, "core/src/main/resources/commands.yml"), "utf8").split("\n")) {
    const head = line.match(/^(\w+):\s*$/), item = line.match(/^ {2}- (\S+)/);
    if (head) current = lists[head[1]] = [];
    else if (item) current.push(item[1]);
  }
  return lists;
}

/** VetoCore's own commands (plugin.yml): name -> true if every player has it. */
function readOwnCommands() {
  const yml = fs.readFileSync(path.join(REPO, "core/src/main/resources/plugin.yml"), "utf8");
  const [commands, permissions] = yml.slice(yml.indexOf("\ncommands:")).split("\npermissions:");
  const own = {};
  for (const block of commands.split(/\n(?= {2}\w)/).slice(1)) {
    const node = block.match(/\n {4}permission: (\S+)/)[1];
    const about = permissions.split(/\n(?= {2}\w)/).find((p) => p.trim().startsWith(`${node}:`)) || "";
    own[block.trim().split(":")[0]] = /default: true/.test(about);
  }
  return own;
}

/** All text in a chat component, whether it came as JSON or NBT. */
function plain(node) {
  if (node === null || node === undefined) return "";
  if (typeof node === "string") {
    if (/^[[{"]/.test(node)) { try { return plain(JSON.parse(node)); } catch { /* just text */ } }
    return node;
  }
  if (Array.isArray(node)) return node.map(plain).join("");
  if (typeof node !== "object") return "";
  if ("type" in node && "value" in node) return node.type === "string" ? node.value : plain(node.value);
  return [node.text, node.translate, node[""], node.extra, node.with].map(plain).join("");
}

(async () => {
  const lists = readLists(), own = readOwnCommands();
  let failed = 0;
  const check = (label, good, detail) => {
    console.log(`${good ? "OK  " : "FAIL"}  ${label}${good ? "" : `\n      ${detail}`}`);
    if (!good) failed++;
  };

  typeInConsole("whitelist off");
  // The newest version this library speaks well (see login-test.cjs).
  const client = mc.createClient({ host: "127.0.0.1", port: 25565, username: NAME, auth: "offline", version: process.env.MC_CLIENT_VERSION || "1.21.4", hideErrors: true });
  const chat = [];
  let shown = [], lists_sent = 0, answers = null, loggedIn = false, registered = false, gone = "";
  client.on("error", (e) => { gone = e.message; });
  client.on("end", (reason) => { gone ||= String(reason); });
  for (const packet of ["disconnect", "kick_disconnect"]) client.on(packet, ({ reason }) => { gone = plain(reason); });
  client.on("add_resource_pack", ({ uuid }) => {
    for (const result of [3, 0]) client.write("resource_pack_receive", { uuid, result }); // accepted, loaded
  });
  client.on("position", ({ teleportId }) => client.write("teleport_confirm", { teleportId }));
  client.on("declare_commands", ({ nodes, rootIndex }) => {
    lists_sent++;
    shown = nodes[rootIndex].children.map((i) => nodes[i].extraNodeData.name);
  });
  client.on("tab_complete", ({ matches }) => { answers = matches.map((m) => m.match); });
  client.on("system_chat", ({ content }) => {
    const text = plain(content);
    chat.push(text);
    const captcha = text.match(/\/captcha (\w+)/i);
    if (captcha) setTimeout(() => client.chat(`/captcha ${captcha[1]}`), 600);
    else if (!registered && /\/register|captcha.*(correct|solved|valid)/i.test(text)) {
      registered = true;
      setTimeout(() => client.chat(`/register ${PASSWORD} ${PASSWORD}`), 600);
    } else if (/success/i.test(text)) loggedIn = true;
  });
  const say = async (line) => {
    chat.length = 0;
    client.chat(line);
    await sleep(1050); // faster than this and Minecraft kicks for spam
    return chat.join(" | ");
  };

  try {
    for (let i = 0; i < 40 && !loggedIn && !gone; i++) await sleep(1000);
    if (!loggedIn) throw new Error(`couldn't log in: ${gone || chat.join(" | ")}`);
    await sleep(3000);

    const checkRank = (rank) => {
      const mine = ["player", ...(STAFF[rank] || [])].flatMap((name) => lists[name]);
      const names = mine.filter((c) => !c.endsWith(":*"));
      const earned = PLAYTIME.slice(0, PLAYTIME.indexOf(rank) + 1);
      const locked = (c) => c in PERKS && !earned.includes(PERKS[c]) && !(c === "enderchest" && lists.admin && STAFF[rank]?.includes("admin"));
      const missing = [...names.filter((c) => !locked(c) && !MAY_BE_MISSING.has(c)), ...Object.keys(own).filter((c) => own[c])]
        .filter((c) => !shown.includes(c));
      const extra = shown.filter((c) => !names.includes(c) && !(c in own) && !SKRIPT.has(c)
        && !(rank === "builder" && lists.worldedit_names?.includes(c)));
      const staffOnly = STAFF[rank] ? [] : shown.filter((c) => own[c] === false);
      const early = shown.filter(locked);
      const wrong = [];
      if (missing.length) wrong.push(`missing: ${missing.join(" ")}`);
      if (extra.length) wrong.push(`shouldn't be there: ${extra.join(" ")}`);
      if (staffOnly.length) wrong.push(`staff commands: ${staffOnly.join(" ")}`);
      if (early.length) wrong.push(`perks not earned yet: ${early.join(" ")}`);
      const more = shown.filter((c) => !lists.player.includes(c) && own[c] !== true && !SKRIPT.has(c));
      check(`${rank}: ${shown.length} commands${more.length && more.length < 80 ? `, on top of the player ones: ${more.sort().join(" ")}` : ""}`,
        !wrong.length, wrong.join("\n      "));
    };

    checkRank("default");
    for (const line of ["/plugins", "/version", "/bukkit:plugins", "/minecraft:me hi", "/minecraft:msg Notch hi", "/lp info", "/mv version", "/dh", "/papi list", "//wand", "/op Notch"]) {
      const said = await say(line);
      check(`player runs ${line}: refused`, /^Unknown command/.test(said), said);
    }
    for (const line of ["/tpr", "/back", "/baltop", "/list", "/warp", "/qs help", "/rules", "/info", "/tell Notch hi"]) {
      const said = await say(line);
      check(`player runs ${line}: works`, said !== "" && !/no(t have)? (permission|access)|unknown.command/i.test(said), said);
    }
    for (const text of ["/", "/lp ", "/co "]) {
      answers = null;
      client.write("tab_complete", { transactionId: 7, text });
      await sleep(1000);
      check(`asking the server to complete "${text}" gives nothing`, !answers?.length, String(answers));
    }

    // WorldEdit's names: whatever builder sees that starts like "worldedit:<name>" for the owner.
    const become = async (rank) => {
      const before = lists_sent;
      typeInConsole(`lp user ${NAME} parent set ${rank}`);
      for (let i = 0; i < 20 && lists_sent === before; i++) await sleep(250);
      await sleep(400);
      if (gone) throw new Error(`kicked as ${rank}: ${gone}`);
      if (lists_sent === before) check(`${rank}: got a new command list`, false, "LuckPerms sent none");
    };
    for (const rank of [...NO_POWERS, ...Object.keys(STAFF).filter((r) => r !== "builder")]) {
      await become(rank);
      checkRank(rank);
    }
    await become("owner");
    lists.worldedit_names = shown.filter((c) => shown.includes(`worldedit:${c}`));
    check(`owner: ${shown.length} commands`, ["op", "stop", "lp", "plugins", "/wand"].every((c) => shown.includes(c)), shown.slice(0, 50).join(" "));
    await become("builder");
    checkRank("builder");
    check("builder has WorldEdit", ["/wand", "/set", "/paste", "brush"].every((c) => shown.includes(c)), shown.join(" "));
  } catch (e) {
    check("the test ran to the end", false, e.message);
  } finally {
    typeInConsole(`lp user ${NAME} parent set default`);
    typeInConsole("whitelist on");
    client.end();
  }
  process.exit(failed ? 1 : 0);
})();
