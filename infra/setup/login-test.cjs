// Checks the login rules of a running server by joining with real network clients:
//   1. a cracked player can join, solve the captcha, /register, and /login the next time
//   2. rejoining from the same address within an hour skips the password (AuthMe session)
//   3. from another address the password is needed, and a wrong one is kicked
//   4. a cracked client can't get in with the name of a paid Minecraft account
//
//   npm install --prefix ~/bots --no-save minecraft-protocol
//   NODE_PATH=~/bots/node_modules node infra/setup/login-test.cjs
//
// Run it on the server machine BEFORE players join: it turns the whitelist off for about a minute and leaves
// one test account (VetoTest_xxxx) behind. What it can't check: a real paid account being logged in by itself.
// That needs someone with one (jado).
const mc = require("minecraft-protocol");
const { execFileSync } = require("node:child_process");
const net = require("node:net");
const path = require("node:path");

const CONSOLE = path.join(__dirname, "..", "server", "console.sh");
const typeInConsole = (command) => execFileSync("bash", [CONSOLE, command], { encoding: "utf8" });
// The newest version this library speaks well. ViaBackwards lets it in, like any player on an older version.
const VERSION = process.env.MC_CLIENT_VERSION || "1.21.4";
const NAME = `VetoTest_${Math.floor(1000 + Math.random() * 9000)}`;
const PASSWORD = `Test-${Math.random().toString(36).slice(2, 12)}`;
const PREMIUM_NAME = "Notch";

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

/** Joins from an address and runs steps: [regex to wait for, reply or null]. Resolves with how it ended. */
function join(username, steps, from = "127.0.0.1") {
  return new Promise((resolve) => {
    const client = mc.createClient({
      host: "127.0.0.1", port: 25565, username, auth: "offline", version: VERSION, hideErrors: true,
      connect: (c) => c.setSocket(net.connect({ host: "127.0.0.1", port: 25565, localAddress: from })),
    });
    const seen = [];
    let step = 0, over = false;
    const end = (how, text) => {
      if (over) return;
      over = true;
      clearTimeout(timer);
      client.end();
      resolve({ how, text, joined, seen });
    };
    let joined = false;
    const timer = setTimeout(() => end("timeout", `waiting for ${steps[step]?.[0] ?? "a kick"}`), 45_000);
    const heard = (text) => {
      if (!text) return;
      seen.push(text);
      const match = steps[step] && text.match(steps[step][0]);
      if (!match) return;
      const reply = steps[step++][1];
      if (reply) setTimeout(() => client.chat(typeof reply === "function" ? reply(match) : reply), 600);
      else end("ok", text);
    };
    client.on("login", () => { joined = true; });
    client.on("add_resource_pack", ({ uuid }) => {
      for (const result of [3, 0]) client.write("resource_pack_receive", { uuid, result }); // accepted, loaded
    });
    client.on("position", ({ teleportId }) => client.write("teleport_confirm", { teleportId }));
    client.on("system_chat", ({ content }) => heard(plain(content)));
    for (const packet of ["disconnect", "kick_disconnect"]) client.on(packet, ({ reason }) => end("kicked", plain(reason)));
    client.on("error", (e) => end("error", e.message));
    client.on("end", (reason) => end("closed", String(reason)));
  });
}

(async () => {
  let failed = 0;
  const check = (label, good, r) => {
    console.log(`${good ? "OK  " : "FAIL"}  ${label}${good ? "" : `\n      got: ${r.how} ${r.text}\n      chat: ${r.seen.join(" | ").slice(0, 1500)}`}`);
    if (!good) failed++;
  };
  const pause = () => new Promise((done) => setTimeout(done, 7000)); // GriefPrevention: 5 s between joins
  typeInConsole("whitelist off");
  try {
    let r = await join(NAME, [
      [/\/captcha (\w+)/i, (m) => `/captcha ${m[1]}`],
      [/\/register|captcha.*(correct|solved|valid)/i, `/register ${PASSWORD} ${PASSWORD}`],
      [/success/i, null],
    ]);
    check("cracked player: captcha, then /register", r.how === "ok", r);

    await pause();
    r = await join(NAME, [[/session reconnection/i, null]]);
    check("same address again: no password needed", r.how === "ok", r);

    // Linux answers on all of 127.x.x.x, so another one of those counts as another player's address.
    await pause();
    r = await join(NAME, [[/\/login/i, "/login not-the-password"]], "127.0.0.2");
    check("another address, wrong password: kicked", r.how === "kicked" && /password/i.test(r.text), r);

    await pause();
    r = await join(NAME, [[/\/login/i, `/login ${PASSWORD}`], [/success|welcome back/i, null]], "127.0.0.2");
    check("another address, right password: logged in", r.how === "ok", r);

    await pause();
    r = await join(PREMIUM_NAME, [[/\/register|\/login|captcha/i, null]]);
    check(`cracked client can't join as ${PREMIUM_NAME} (a paid account)`, !r.joined && r.how !== "timeout" && r.how !== "ok", r);
    console.log(`      it was told: ${r.how} ${r.text}`);
  } finally {
    typeInConsole("whitelist on");
  }
  process.exit(failed ? 1 : 0);
})();
