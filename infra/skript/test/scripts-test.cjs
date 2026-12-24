// Runs our Skript scripts on a real server: do they load without errors, and does each one do what it says?
// Only for the throwaway server of the "Install rehearsal" workflow: it moves the world spawn, spawns and kills
// monsters and gives a test account money. It refuses to run anywhere else.
const { execFile } = require("node:child_process");
const { promisify } = require("node:util");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const mc = require("minecraft-protocol");

if (!process.env.GITHUB_ACTIONS) {
  console.log("This changes the world and the economy. It only runs on the throwaway server in GitHub Actions.");
  process.exit(2);
}
const CONSOLE = path.join(__dirname, "..", "..", "server", "console.sh");
const SERVER = process.env.SERVER_DIR || path.join(os.homedir(), "vetosmp");
// Never blocks: the bot has to answer keep-alives while we type, or the server drops it after 30 seconds.
const say = async (command, wait = 1) =>
  (await promisify(execFile)("bash", [CONSOLE, command], { encoding: "utf8", env: { ...process.env, WAIT: String(wait) } })).stdout;
const sleep = (ms) => new Promise((done) => setTimeout(done, ms));
const NAME = `VetoTest_${Math.floor(1000 + Math.random() * 9000)}`;
const PASSWORD = `Test-${Math.random().toString(36).slice(2, 12)}`;

let failed = 0;
const check = (label, good, got = "") => {
  console.log(`${good ? "OK  " : "FAIL"}  ${label}${good ? "" : `\n      got: ${String(got).slice(0, 2500)}`}`);
  if (!good) failed++;
};
/** All text in a packet, whatever shape the chat component has. */
const text = (packet) => JSON.stringify(packet, (_, v) => (typeof v === "bigint" ? String(v) : v));

function join() {
  const client = mc.createClient({ host: "127.0.0.1", port: 25565, username: NAME, auth: "offline", version: "1.21.4", hideErrors: true });
  const seen = [];
  client.seen = seen;
  client.at = null;
  client.on("packet", (data, meta) => {
    if (["system_chat", "set_title_text", "set_title_subtitle", "action_bar", "sound_effect", "world_particles", "set_passengers", "kick_disconnect"].includes(meta.name)) {
      seen.push(`${meta.name} ${text(data)}`);
    }
  });
  client.on("add_resource_pack", ({ uuid }) => { for (const result of [3, 0]) client.write("resource_pack_receive", { uuid, result }); });
  client.on("position", (p) => { client.at = p; client.write("teleport_confirm", { teleportId: p.teleportId }); });
  client.on("error", (e) => seen.push(`error ${e.message}`));
  client.on("system_chat", (p) => {
    const line = text(p);
    const captcha = line.match(/\/captcha (\w+)/i);
    if (captcha && !client.captcha) { client.captcha = true; setTimeout(() => client.chat(`/captcha ${captcha[1]}`), 600); }
    else if (/\/register/i.test(line) && !client.registered) { client.registered = true; setTimeout(() => client.chat(`/register ${PASSWORD} ${PASSWORD}`), 1500); }
  });
  client.saw = (re) => seen.some((line) => re.test(line));
  client.waitFor = async (re, ms = 30_000) => {
    for (const end = Date.now() + ms; Date.now() < end; await sleep(200)) if (client.saw(re)) return true;
    return false;
  };
  return client;
}
const serverLog = () => fs.readFileSync(path.join(SERVER, "logs", "latest.log"), "utf8").replace(/\x1b\[[0-9;]*m/g, "");
const dollars = (m) => Number(m[1].replace(/,/g, ""));
/** What the log says the player has, minus what VetoCore gave them until then (its random daily quest can be "Kill 15 zombies"). */
const earned = (log) => {
  const last = [...log.matchAll(new RegExp(`Balance of ${NAME}: \\$([\\d,.]+)`, "g"))].at(-1);
  if (!last) return NaN;
  const gifts = log.slice(0, last.index).matchAll(new RegExp(`\\$([\\d,.]+) added to ${NAME} account`, "g"));
  return [...gifts].reduce((sum, m) => sum - dollars(m), dollars(last));
};
const balance = async () => {
  const before = serverLog().length;
  await say(`essentials:balance ${NAME}`, 1.5);
  const log = serverLog();
  return log.slice(before).includes(`Balance of ${NAME}`) ? earned(log) : NaN;
};
/** Kills one summoned zombie as the player. Tag veto_wild = "it spawned by itself". */
let preys = 0;
const hunt = async (nbt, how = `minecraft:player_attack by ${NAME}`) => {
  const tag = `prey${++preys}`; // its own tag: a dead one lies around for a second and would catch the next hit
  await say(`execute at ${NAME} run summon minecraft:zombie ~3 ~ ~ {NoAI:1b,Tags:["${tag}",${nbt}`, 0.3);
  await say(`damage @e[tag=${tag},limit=1] 1000 ${how}`, 0.6);
};

/** How many entities of a type are near a spot. The hub has holograms of its own, so checks compare before and after. */
const count = async (type, at, radius) => {
  const out = await say(`execute in minecraft:overworld positioned ${at} if entity @e[type=minecraft:${type},distance=..${radius}]`, 1);
  if (/Test failed/i.test(out)) return 0;
  return Number((out.match(/Test passed\D*(\d+)/i) || [])[1] ?? NaN);
};

(async () => {
  const reload = await say("sk reload all", 8);
  check("all scripts load without errors", /reloaded|success/i.test(reload) && !/error|Can't understand|warning/i.test(reload.replace(/(no|0|without) errors?/gi, "")), reload);

  // A spawn high in the air: the sleigh's path is clear there, like in the hub, and no other monsters come near.
  await say("whitelist off");
  await say("gamerule minecraft:spawn_mobs false");
  await say("execute in minecraft:overworld run setworldspawn 0 200 0");
  await say("execute in minecraft:overworld run forceload add -48 -120 48 16", 6);
  await say("execute in minecraft:overworld run fill -4 199 -4 4 199 4 minecraft:glass");
  let c = join();
  try {
    check("login streak bells play after registering", await c.waitFor(/^sound_effect.*"volume":0\.(7|69)/, 60_000), c.seen.slice(-25).join("\n"));
    check("first visit: no 'Welcome back' (VetoCore greets new players)", !c.saw(/title.*Welcome back/));
    await sleep(4000);
    const bells = c.seen.filter((l) => /^sound_effect.*"volume":0\.(7|69)/.test(l)).length;
    check("login streak: three bells", bells === 3, `${bells}\n${c.seen.filter((l) => l.startsWith("sound")).join("\n")}`);
    await say(`gamemode survival ${NAME}`);
    await say(`effect give ${NAME} minecraft:resistance infinite 4 true`);
    await say(`execute in minecraft:overworld run minecraft:tp ${NAME} 0 200 0`, 2);

    // --- emotes
    for (const [cmd, line] of [["wave", /waves\./], ["dance", /is dancing/], ["cheer", /cheers!/]]) {
      c.chat(`/${cmd}`);
      check(`/${cmd}`, await c.waitFor(line, 4000), c.seen.slice(-8).join("\n"));
      await sleep(1000);
    }
    c.chat("/wave");
    check("emotes have a cooldown", await c.waitFor(/Wait a few seconds|Catch your breath|Save some/, 3000), c.seen.slice(-5).join("\n"));

    // --- coins for wild monsters
    let money = await balance();
    await hunt('"veto_wild"]}');
    check("hub kill pays nothing", await balance() === money, `${money} -> ${await balance()}`);
    await say("execute in minecraft:overworld run forceload add 990 -16 1210 16", 5);
    const place = async (x) => {
      await say(`execute in minecraft:overworld run fill ${x - 4} 199 -4 ${x + 4} 199 4 minecraft:glass`);
      await say(`execute in minecraft:overworld run minecraft:tp ${NAME} ${x} 200 0`, 2);
    };
    await place(1000);
    money = await balance();
    await hunt('"veto_wild"]}');
    check("wild monster pays $2", await balance() === money + 2, `${money} -> ${await balance()}`);
    money = await balance();
    await hunt('"other"]}');
    check("spawned by a spawner, egg or command: nothing", await balance() === money, `${money} -> ${await balance()}`);
    await hunt('"veto_wild"],CustomName:"Bob"}');
    check("named: nothing", await balance() === money, `${money} -> ${await balance()}`);
    await hunt('"veto_wild"],IsBaby:1b}');
    check("baby: nothing", await balance() === money, `${money} -> ${await balance()}`);
    await hunt('"veto_wild"]}', "minecraft:fall");
    check("killed by a fall (drop farm): nothing", await balance() === money, `${money} -> ${await balance()}`);
    for (let i = 0; i < 8; i++) await say(`execute at ${NAME} run summon minecraft:zombie ~3 ~ ~ {NoAI:1b,Tags:["crowd"]}`, 0.1);
    await hunt('"veto_wild"]}');
    check("crowded: nothing", await balance() === money, `${money} -> ${await balance()}`);
    await say("minecraft:kill @e[tag=crowd]"); // plain "kill" is EssentialsX's, which only kills players

    // One place pays 10 kills an hour, and one is used. 9 more also just fit the 10-a-minute limit.
    await sleep(2000); // until the dead crowd is gone
    check("the crowd is gone", /Test passed/i.test(await say("execute unless entity @e[tag=crowd]")));
    const after = [];
    for (let i = 0; i < 9; i++) { await hunt('"veto_wild"]}'); after.push(await balance()); }
    check("ten kills in one place pay", after.at(-1) === money + 18, `${money} -> ${after}`);

    // --- sleigh
    await say(`execute in minecraft:overworld run minecraft:tp ${NAME} 0 200 0`, 2);
    await say("sleighmode off"); c.chat("/sleigh");
    check("/sleigh is off after /sleighmode off", await c.waitFor(/parked until December/, 3000), c.seen.slice(-5).join("\n"));
    await say("sleighmode on");
    // The hub is a protected region, where WorldGuard stops visitors from mounting anything. The same here, with the hub's own ride line.
    await say("rg flag -w world __global__ passthrough deny");
    const ride = fs.readFileSync(path.join(__dirname, "..", "..", "..", "spawn", "hub-commands-vault.txt"), "utf8").match(/^rg flag -w %world% spawn (ride .*)$/m);
    if (ride) await say(`rg flag -w world __global__ ${ride[1]}`);
    const parts = await count("block_display", "0 200 0", 130);
    await sleep(3000);
    c.chat("/sleigh");
    check("/sleigh: the player sits in it", await c.waitFor(/set_passengers/, 6000), c.seen.slice(-8).join("\n"));
    const spot = async () => ((await say(`data get entity ${NAME} Pos`, 0.7)).match(/\[(-?[\d.]+)d, (-?[\d.]+)d, (-?[\d.]+)d\]/) || []).slice(1).map(Number);
    const a = await spot(); await sleep(4000); const b = await spot();
    check("the sleigh carries them along the path", a.length && b.length && Math.hypot(a[0] - b[0], a[2] - b[2]) > 10 && b[1] > 205, `${a} -> ${b}`);
    await sleep(46_000);
    const end = await spot();
    check("the ride ends where it started", end.length && Math.hypot(end[0], end[2]) < 3 && Math.abs(end[1] - 200) < 3, end);
    const left = await count("block_display", "0 200 0", 130);
    check("no sleigh parts left behind", left === parts, `${parts} -> ${left}`);
    c.chat("/sleigh");
    check("second ride right away: the reindeer rest", await c.waitFor(/reindeer need a rest/, 3000), c.seen.slice(-5).join("\n"));

    // The ride took longer than a minute limit lasts, so from here only the per-place limit can say no.
    await place(1000);
    money = await balance();
    await hunt('"veto_wild"]}');
    check("the same place has dried up", await balance() === money, `${money} -> ${await balance()}`);
    await place(1200);
    await hunt('"veto_wild"]}');
    check("another place still pays", await balance() === money + 2, `${money} -> ${await balance()}`);
    await sleep(2000);
    const popups = [await count("text_display", "1000 200 0", 50), await count("text_display", "1200 200 0", 50)];
    check("no popups left behind", popups.every((n) => n === 0), popups);

    // --- goodbye and coming back
    await say(`lp user ${NAME} parent add mayor`, 3);
    c.end();
    await sleep(8000);
    c = join();
    check("next visit: 'Welcome back' title", await c.waitFor(/title.*Welcome back/, 30_000), c.seen.slice(-20).join("\n"));
    check("the mayor's entrance is announced", await c.waitFor(/Make way! Mayor/, 6000), c.seen.slice(-10).join("\n"));
    await sleep(4000);
    // Log out in the middle of a ride: must not come back in the air.
    await say(`execute in minecraft:overworld run minecraft:tp ${NAME} 0 200 0`, 2);
    c.chat("/sleigh");
    const rode = await c.waitFor(/set_passengers/, 6000);
    await sleep(5000);
    c.end();
    await sleep(8000);
    c = join();
    await c.waitFor(/title.*Welcome back/, 30_000);
    const back = await spot();
    check("logging out mid-ride puts you back on the ground", rode && Math.hypot(back[0], back[2]) < 3 && Math.abs(back[1] - 200) < 3, `rode=${rode} ${back}`);
  } finally {
    c.end();
    await say("sleighmode auto");
    await say("whitelist on");
  }
  const log = serverLog();
  if (failed) console.log("Server log about the player:\n" + log.split("\n").filter((l) => l.includes(NAME)).slice(-40).join("\n").slice(0, 6000));
  const bad = log.split("\n").filter((l) => /Severe Error|\[Skript\].*(error|exception)/i.test(l) && !/no errors|without errors/i.test(l));
  check("no Skript errors in the log", bad.length === 0, bad.slice(0, 15).join("\n"));
  process.exit(failed ? 1 : 0);
})().catch((e) => { console.error(e); process.exit(1); });
