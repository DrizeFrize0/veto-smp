// probe version
const mc = require("minecraft-protocol");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs");
const path = require("node:path");
const CONSOLE = path.join(__dirname, "..", "server", "console.sh");
const con = (c, wait = "1") => execFileSync("bash", [CONSOLE, c], { encoding: "utf8", env: { ...process.env, WAIT: wait } });
const NAME = `VetoPerm_${Math.floor(1000 + Math.random() * 9000)}`;
const PW = `Test-${Math.random().toString(36).slice(2, 12)}`;
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
function plain(node) {
  if (node === null || node === undefined) return "";
  if (typeof node === "string") { if (/^[[{"]/.test(node)) { try { return plain(JSON.parse(node)); } catch {} } return node; }
  if (Array.isArray(node)) return node.map(plain).join("");
  if (typeof node !== "object") return "";
  if ("type" in node && "value" in node) return node.type === "string" ? node.value : plain(node.value);
  return [node.text, node.translate, node[""], node.extra, node.with].map(plain).join("");
}
(async () => {
  con("whitelist off");
  const c = mc.createClient({ host: "127.0.0.1", port: 25565, username: NAME, auth: "offline", version: "1.21.4" });
  const chat = []; let cmds = null, n = 0, tab = null, in_ = false;
  c.on("error", (e) => console.log("ERR", String(e.message).slice(0, 300)));
  c.on("end", (r) => console.log("END", r));
  for (const p of ["disconnect", "kick_disconnect"]) c.on(p, ({ reason }) => console.log("KICK", plain(reason)));
  c.on("add_resource_pack", ({ uuid }) => { for (const result of [3, 0]) c.write("resource_pack_receive", { uuid, result }); });
  c.on("position", ({ teleportId }) => c.write("teleport_confirm", { teleportId }));
  c.on("declare_commands", (p) => { n++; const root = p.nodes[p.rootIndex]; cmds = root.children.map((i) => p.nodes[i].extraNodeData?.name).sort(); });
  c.on("tab_complete", (p) => { tab = p.matches.map((m) => m.match); });
  let registered = false;
  c.on("system_chat", ({ content }) => {
    const t = plain(content); chat.push(t);
    const m = t.match(/\/captcha (\w+)/i);
    if (m) setTimeout(() => c.chat(`/captcha ${m[1]}`), 600);
    else if (!registered && /\/register|captcha.*(correct|solved|valid)/i.test(t)) { registered = true; setTimeout(() => c.chat(`/register ${PW} ${PW}`), 600); }
    else if (/success/i.test(t)) in_ = true;
  });
  for (let i = 0; i < 40 && !in_; i++) await sleep(1000);
  console.log("logged in:", in_, "declare packets", n);
  const out = { groups: {}, replies: {} };
  await sleep(4000);
  const groups = ["default", "settler", "explorer", "veteran", "legend", "founder", "creator", "booster", "ambassador", "mayor", "jrmedia", "media", "srmedia", "builder", "helper", "trialmod", "mod", "srmod", "admin", "dev", "headmanager", "owner"];
  for (const g of groups) {
    const before = n;
    if (g !== "default") con(`lp user ${NAME} parent set ${g}`);
    for (let i = 0; i < 12 && n === before && g !== "default"; i++) await sleep(500);
    await sleep(700);
    out.groups[g] = cmds; console.log(g, cmds?.length, "updates", n - before);
    if (g === "default" || g === "mod") {
      for (const line of ["/plugins", "/version", "/bukkit:plugins", "/minecraft:me hi", "/me hi", "/tpr", "/back", "/baltop", "/ignore Notch", "/homes", "/list", "/help", "/rules", "/spawn", "/warp", "/trade", "/sit", "/skin", "/npc", "/dh", "/gmusic", "/portal", "/co i", "/vulcan", "/viaver", "/tab", "/axir", "/grave", "/chunky", "/mv", "/rg list", "//wand", "/tps", "/seed", "/afk", "/r hi", "/near", "/lp", "/authme", "/premium", "/papi", "/sk", "/quickshop", "/voicechat", "/packetevents", "/protocol", "/ase", "/sort"]) {
        chat.length = 0; c.chat(line); await sleep(650); (out.replies[g] ??= {})[line] = chat.join(" | ").slice(0, 300);
      }
      tab = null; c.write("tab_complete", { transactionId: 7, text: "/" }); await sleep(1500); out[`tab_${g}`] = tab;
    }
  }
  con("whitelist on");
  fs.writeFileSync(process.argv[2] || "perms.json", JSON.stringify(out, null, 1));
  process.exit(0);
})();
