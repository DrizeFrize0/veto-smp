// Checks the rentable spawn houses on a running server with real network clients and the real WorldGuard:
// rent, build inside and not outside, ban, evict, get your things back, rent taken while offline, not paying.
//
//   NODE_PATH=~/bots/node_modules node infra/setup/houses-test.cjs
//
// ONLY for a throwaway server (CI rehearsal). It moves hub.center, replaces houses.yml and restarts the server.
const mc = require("minecraft-protocol");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs");
const path = require("node:path");

if (!process.env.CI) { console.error("Only for a throwaway server. This would break a real one."); process.exit(2); }
const SERVER = process.env.SERVER_DIR || path.join(process.env.HOME, "vetosmp");
const CONSOLE = path.join(__dirname, "..", "server", "console.sh");
const con = (command, wait = 1) => execFileSync("bash", [CONSOLE, command], { encoding: "utf8", env: { ...process.env, WAIT: String(wait) } });
const sleep = (ms) => new Promise((done) => setTimeout(done, ms));
const VERSION = process.env.MC_CLIENT_VERSION || "1.21.4";
const id = Math.floor(1000 + Math.random() * 9000);
const PASSWORD = "Test-houses-123";
const HUB = [0, 200, 0];

const HOUSES = `homes:
  west-1: {name: Test Loft, feature: A nice view, tier: low, min: [20, 0, -3], max: [26, 5, 3], door: [27, 0, 0], sign: [28, 1, 1], spawn: [26, 0, 0], yaw: 90}
  west-6: {tier: high, min: [20, 0, 17], max: [26, 5, 23], door: [27, 0, 20], sign: [28, 1, 21], spawn: [26, 0, 20], yaw: 90}
`;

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

class Player {
  constructor(name) { this.name = name; this.chat = []; }
  async join() {
    this.chat = []; this.acks = 0; this.sequence = 0;
    const c = this.client = mc.createClient({ host: "127.0.0.1", port: 25565, username: this.name, auth: "offline", version: VERSION, hideErrors: true });
    c.on("add_resource_pack", ({ uuid }) => { for (const result of [3, 0]) c.write("resource_pack_receive", { uuid, result }); });
    // The server ignores clicks until the client says it has loaded, and stops sending chunks nobody confirms.
    const pos = { x: 0, y: 0, z: 0 };
    c.on("position", (p) => {
      for (const k of ["x", "y", "z"]) pos[k] = (p.flags?.[k] ? pos[k] : 0) + p[k];
      c.write("teleport_confirm", { teleportId: p.teleportId });
      c.write("position_look", { ...pos, yaw: 0, pitch: 0, flags: { onGround: true, hasHorizontalCollision: false } });
      if (!this.ticking) {
        c.write("player_loaded", {});
        this.ticking = setInterval(() => c.write("tick_end", {}), 50);
      }
    });
    c.on("ping", ({ id: n }) => c.write("pong", { id: n }));
    c.on("end", () => { clearInterval(this.ticking); this.ticking = null; });
    c.on("acknowledge_player_digging", () => { this.acks++; });
    c.on("chunk_batch_finished", () => c.write("chunk_batch_received", { chunksPerTick: 20 }));
    c.on("system_chat", ({ content }) => this.chat.push(plain(content)));
    for (const p of ["disconnect", "kick_disconnect"]) c.on(p, ({ reason }) => this.chat.push(`KICKED ${plain(reason)}`));
    c.on("error", (e) => this.chat.push(`ERROR ${e.message}`));
    const m = await this.wait(/\/captcha (\w+)|session reconnection|\/register|\/login/i, 45);
    if (m[1]) { c.chat(`/captcha ${m[1]}`); await this.wait(/\/register|captcha.*(correct|solved|valid)/i); }
    if (!/session/i.test(m[0])) {
      c.chat(/\/login/i.test(m[0]) ? `/login ${PASSWORD}` : `/register ${PASSWORD} ${PASSWORD}`);
      await this.wait(/success|welcome back/i);
    }
    await sleep(3000);
  }
  async wait(pattern, seconds = 20) {
    for (let i = 0; i < seconds * 5; i++) {
      for (const [n, line] of this.chat.entries()) {
        const m = line.match(pattern);
        if (m) { this.chat.splice(0, n + 1); return m; }
      }
      await sleep(200);
    }
    throw new Error(`${this.name} waited for ${pattern}, saw: ${this.chat.join(" | ").slice(-1500)}`);
  }
  async run(command, answer) { this.chat = []; this.client.chat(command); return this.wait(answer); }
  async dig(x, y, z) {
    this.chat = [];
    this.client.write("block_dig", { status: 0, location: { x, y, z }, face: 1, sequence: ++this.sequence });
    await sleep(700);
  }
  /** Left click without breaking. */
  async hit(x, y, z) {
    this.chat = [];
    this.client.write("block_dig", { status: 0, location: { x, y, z }, face: 3, sequence: ++this.sequence });
    this.client.write("block_dig", { status: 1, location: { x, y, z }, face: 3, sequence: ++this.sequence });
    await sleep(1500);
  }
  /** Why a click may have done nothing: did the server see it, and as what? */
  why() {
    const mode = con(`data get entity ${this.name} playerGameType`).match(/data: (\d)/)?.[1];
    const seen = fs.readFileSync(path.join(SERVER, "logs/latest.log"), "utf8").split("\n").filter((l) => l.includes(`CLICK ${this.name}`)).slice(-8);
    return `chat: ${this.chat.join(" | ")}\n      ${this.sequence} clicks, ${this.acks} answered, game mode ${mode}, holding ${con(`data get entity ${this.name} SelectedItem`).match(/minecraft:\w+/)?.[0]}, at ${position(this.name)}\n      ${seen.join("\n      ")}`;
  }
  leave() { this.client.end(); }
}

let failed = 0;
const check = (label, good, detail = "") => {
  console.log(`${good ? "OK  " : "FAIL"}  ${label}${good ? "" : `\n      ${String(detail).slice(-1500)}`}`);
  if (!good) failed++;
};
const at = (x, y, z) => `${HUB[0] + x} ${HUB[1] + y} ${HUB[2] + z}`;
const isBlock = (x, y, z, block) => /Test passed/i.test(con(`execute in minecraft:overworld if block ${at(x, y, z)} ${block}`));
const position = (name) => (con(`data get entity ${name} Pos`).match(/\[(-?[\d.]+)d, (-?[\d.]+)d, (-?[\d.]+)d\]/) || []).slice(1).map(Number);
const balance = (name) => Number((con(`balance ${name}`).match(/\$([\d,.]+)/) || [])[1]?.replaceAll(",", ""));

async function restart() {
  execFileSync("sudo", ["systemctl", "restart", "vetosmp"]);
  for (let i = 0; i < 100; i++) {
    await sleep(3000);
    if (fs.readFileSync(path.join(SERVER, "logs/latest.log"), "utf8").includes("Done (")) { await sleep(5000); return; }
  }
  throw new Error("the server didn't come back");
}

(async () => {
  const a = new Player(`HouseA_${id}`), b = new Player(`HouseB_${id}`);
  fs.writeFileSync(path.join(SERVER, "plugins/VetoCore/houses.yml"), HOUSES);
  const scripts = path.join(SERVER, "plugins/Skript/scripts");
  if (fs.existsSync(scripts)) fs.writeFileSync(path.join(scripts, "clicks.sk"), ["lowest", "monitor"].flatMap((when) => ["click", "break"].map((what) =>
    `on any ${what} with priority ${when}:\n    if event is cancelled:\n        send "CLICK %player% ${what} ${when} %event-block% cancelled" to console\n    else:\n        send "CLICK %player% ${what} ${when} %event-block% allowed" to console\n`)).join("\n"));
  await restart();
  con("whitelist off");
  con("execute in minecraft:overworld run forceload add 0 -16 48 40", 5);
  for (const z of [0, 20]) {
    con(`execute in minecraft:overworld run fill ${at(19, -1, z - 4)} ${at(30, 6, z + 4)} stone hollow`);
    con(`execute in minecraft:overworld run fill ${at(27, 0, z)} ${at(27, 1, z)} air`);
    con(`execute in minecraft:overworld run setblock ${at(20, 0, z)} bookshelf`);
  }
  con(`vetosetup hub ${HUB.join(" ")}`, 25);
  con("rg flag -w world __global__ passthrough deny");   // stands in for the "spawn" region: only house members build

  await a.join();
  await b.join();
  for (const p of [a, b]) con(`eco set ${p.name} 5000`);
  con(`mayor admin appoint ${b.name}`);

  check("/house rent asks first", await a.run("/house rent west-1", /Rent Test Loft for \$1,500 a week/).then(() => balance(a.name) === 5000));
  await a.run("/house rent west-1 confirm", /is yours/);
  check("the first week is paid", balance(a.name) === 3500, balance(a.name));
  check("15% went to the mayor", balance(b.name) === 5225, balance(b.name));
  check("a second house is refused", !!await a.run("/house rent west-6 confirm", /already rent a house/));
  check("a rented house can't be rented again", !!await b.run("/house rent west-1 confirm", /already rented/));
  const region = con("rg info -w world house-west-1", 3);
  check("the WorldGuard region has the renter and sits above spawn", new RegExp(a.name, "i").test(region) && /priority=10/i.test(region), region);

  // Building: creative breaks a block with one packet (not with a sword in hand, so the starter kit goes).
  for (const p of [a, b]) { con(`clear ${p.name}`); con(`gamemode creative ${p.name}`); con(`execute in minecraft:overworld run tp ${p.name} ${at(23, 0, 0)}`); }
  con(`execute in minecraft:overworld run setblock ${at(23, 0, 1)} oak_planks`);
  await b.dig(HUB[0] + 23, HUB[1], HUB[2] + 1);
  check("a stranger can't break inside", isBlock(23, 0, 1, "oak_planks") && /can.t break/i.test(b.chat.join()), b.why());
  await a.run(`/house trust ${b.name}`, /can now build/);
  await b.dig(HUB[0] + 23, HUB[1], HUB[2] + 1);
  check("a trusted player can", isBlock(23, 0, 1, "air"), b.why());
  await a.dig(HUB[0] + 20, HUB[1], HUB[2]);
  check("the renter can take the furniture out", isBlock(20, 0, 0, "air"), a.why());
  await a.dig(HUB[0] + 23, HUB[1] - 1, HUB[2]);
  check("the renter can't break the floor", isBlock(23, -1, 0, "stone"));
  await a.dig(HUB[0] + 20, HUB[1] - 1, HUB[2]);
  await a.dig(HUB[0] + 19, HUB[1], HUB[2]);
  check("the renter can't break a wall", isBlock(19, 0, 0, "stone"));

  await a.run(`/house ban ${b.name}`, /can't come into your house/);
  await sleep(500);
  check("banning puts them outside", position(b.name)[0] >= 28, position(b.name));
  con(`execute in minecraft:overworld run tp ${b.name} ${at(23, 0, 0)}`);
  check("a banned player can't teleport in", position(b.name)[0] >= 28, position(b.name));
  await a.run(`/house unban ${b.name}`, /can come in again/);
  con(`execute in minecraft:overworld run tp ${b.name} ${at(23, 0, 0)}`);
  check("after unban they can", Math.floor(position(b.name)[0]) === HUB[0] + 23, position(b.name));

  // A chest shop inside the house (the ban also took B off the trusted list): the renter makes it, a stranger buys, but can't open the chest.
  await a.run("/house type shop", /is now a shop/);
  con(`execute in minecraft:overworld run setblock ${at(23, 0, -2)} chest{Items:[{Slot:0b,id:"minecraft:iron_ingot",count:20}]}`);
  for (const p of [a, b]) { con(`gamemode survival ${p.name}`); con(`clear ${p.name}`); con(`execute in minecraft:overworld run tp ${p.name} ${at(23, 0, 0)}`); con(`eco set ${p.name} 1000`); }
  a.client.write("held_item_slot", { slotId: 0 });
  await sleep(1000);
  con(`minecraft:item replace entity ${a.name} weapon.mainhand with iron_ingot 1`);
  await sleep(1000);
  await a.hit(HUB[0] + 23, HUB[1], HUB[2] - 2);
  a.client.chat("10");
  await sleep(3000);
  check("the renter is asked for a price", /how much you wish to trade/i.test(a.chat.join(" | ")), a.why());
  await b.hit(HUB[0] + 23, HUB[1], HUB[2] - 2);
  const prompt = b.chat.join(" | ");
  check("clicking the shop asks a stranger how many", /Shop Information.*how many you wish to BUY/is.test(prompt), b.why());
  b.client.chat("2");
  await sleep(3000);
  // 2 x $10, plus QuickShop's 5% tax
  check("a stranger can buy from it", con(`data get entity ${b.name} Inventory`, 2).includes("iron_ingot") && balance(b.name) === 979, `${balance(b.name)} ${b.chat.join(" | ")}`);
  // Nobody may turn the renter's chest into their own shop and sell what's in it.
  con(`execute in minecraft:overworld run setblock ${at(21, 0, -2)} chest{Items:[{Slot:0b,id:"minecraft:iron_ingot",count:20}]}`);
  con(`clear ${b.name}`);
  b.client.write("held_item_slot", { slotId: 0 });
  await sleep(1000);
  con(`minecraft:item replace entity ${b.name} weapon.mainhand with iron_ingot 1`);
  await sleep(1000);
  await b.hit(HUB[0] + 21, HUB[1], HUB[2] - 2);
  b.client.chat("1");
  await sleep(3000);
  const tried = b.chat.join(" | ");
  await b.hit(HUB[0] + 21, HUB[1], HUB[2] - 2);
  check("a stranger can't make a shop out of the renter's chest", !/Shop Information|control panel/i.test(b.chat.join(" | ")) && !isBlock(21, 0, -1, "oak_wall_sign"), `${tried} || ${b.chat.join(" | ")}`);
  console.log(`      (they were told: ${tried})`);
  con(`minecraft:item replace entity ${a.name} weapon.mainhand with air`);

  // Moving out: everything a renter can put in a room comes back.
  const put = (x, y, z, block) => con(`execute in minecraft:overworld run setblock ${at(x, y, z)} ${block}`);
  put(22, 0, 2, 'chest{Items:[{Slot:0b,id:"minecraft:diamond",count:5}]}');
  put(23, 0, 2, 'red_shulker_box{Items:[{Slot:0b,id:"minecraft:netherite_ingot",count:7}]}');
  put(24, 0, 2, "gold_block");
  con(`execute in minecraft:overworld run summon item ${at(24, 1, -2)} {Item:{id:"minecraft:emerald",count:9}}`);
  con(`execute in minecraft:overworld run summon armor_stand ${at(22, 0, -2)} {equipment:{head:{id:"minecraft:golden_helmet",count:1}}}`);
  con(`clear ${a.name}`);
  const evicted = con("house evict west-1 confirm", 4);
  check("staff can evict", /emptied, \d+ stacks saved/.test(evicted), evicted);
  check("the room is empty and the furniture is back", isBlock(24, 0, 2, "air") && isBlock(22, 0, 2, "air") && isBlock(20, 0, 0, "bookshelf"));
  put(23, 0, -2, 'chest{Items:[{Slot:0b,id:"minecraft:iron_ingot",count:20}]}');
  await b.hit(HUB[0] + 23, HUB[1], HUB[2] - 2);
  check("the shop is gone after moving out", !/Shop Information/.test(b.chat.join(" | ")), b.chat.join(" | "));
  put(23, 0, -2, "air");
  await a.run("/house collect", /Got \d+ stacks/);
  const bag = con(`data get entity ${a.name} Inventory`, 2);
  for (const item of ["diamond", "netherite_ingot", "gold_block", "emerald", "armor_stand", "golden_helmet", "chest", "red_shulker_box"]) {
    check(`got back: ${item}`, bag.includes(`minecraft:${item}"`), bag);
  }
  check("the house's own bookshelf isn't handed out", !bag.includes("bookshelf"), bag);
  check("the diamonds came once", (bag.match(/minecraft:diamond"/g) || []).length === 1, bag);
  await a.run("/house collect", /Nothing is waiting/);
  check("nothing left to collect", true);

  // Rent while offline: A pays, B can't.
  for (const p of [a, b]) con(`eco set ${p.name} 5000`);
  con(`gamemode survival ${a.name}`);
  await a.run("/house rent west-1 confirm", /is yours/);
  await b.run("/house rent west-6 confirm", /is yours/);
  put(24, 0, 22, "gold_block");
  const before = balance(a.name);
  con(`eco set ${b.name} 0`);
  a.leave(); b.leave();
  con("mayor admin remove");
  execFileSync("sudo", ["systemctl", "stop", "vetosmp"]);
  const now = Date.now(), day = 86400000;
  const python = `import sqlite3,sys;c=sqlite3.connect(sys.argv[1]);c.execute("UPDATE rentals SET paid_until=? WHERE house='west-1'",(${now - 3600000},));c.execute("UPDATE rentals SET paid_until=? WHERE house='west-6'",(${now - 4 * day},));c.commit()`;
  execFileSync("python3", ["-c", python, path.join(SERVER, "plugins/VetoCore/houses.db")]);
  await restart();
  await sleep(45000);
  check("rent is taken while the renter is offline", balance(a.name) === before - 1500, `${before} -> ${balance(a.name)}`);
  const list = con("house rentals", 2);
  check("who paid keeps the house, who didn't loses it", list.includes(`west-1: ${a.name}`) && !list.includes("west-6:"), list);
  check("the lost house is empty", isBlock(24, 0, 22, "air") && isBlock(20, 0, 20, "bookshelf"));
  await b.join();
  await b.run("/house collect", /Got \d+ stacks/);
  check("their things still come back", con(`data get entity ${b.name} Inventory`, 2).includes("gold_block"));
  b.leave();
  con("whitelist on");
  const log = fs.readFileSync(path.join(SERVER, "logs/latest.log"), "utf8").split("\n").filter((l) => /VetoCore.*(WARN|Exception)|houses?\..*Exception|WARN.*VetoCore.*ouse/i.test(l));
  check("no house warnings in the log", log.length === 0, log.join("\n"));
  process.exit(failed ? 1 : 0);
})().catch((e) => { console.log(`FAIL  ${e.message}`); process.exit(1); });
