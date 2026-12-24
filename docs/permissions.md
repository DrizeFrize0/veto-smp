# Who can do what

Two locks, and a command needs both:

1. **LuckPerms** gives each rank its permissions: `infra/server/luckperms-setup.txt`. It empties every rank first, so that file is the whole truth.
2. **VetoCore's command lists** decide which commands a rank sees in tab-complete and may run: `core/src/main/resources/commands.yml`. Anything not listed is hidden and answers "Unknown command". `plugin:command` (like `/minecraft:me`) is always refused.

## Ranks

Staff ranks include everything above them in the table, except Dev and Builder, which stand alone.

| Rank | Gets, on top of the rank before |
| --- | --- |
| **Everyone** | Login, homes (3), `/spawn` `/warp` `/tpr` `/tpa` `/back`, messages, money, `/sell`, starter kit, claims, player shops, trading, sit/lay/crawl, `/wave` `/dance` `/cheer` `/sleigh`, armor stand editor, skins, VetoCore's player commands (`/menu` `/ah` `/clan` `/mayor` `/quests` ...) |
| Settler, Explorer, Veteran, Legend | `/hat`; `/workbench`, 5 homes; `/enderchest`, 6 homes; `/anvil`, `/ptime`, 8 homes |
| Founder, Creator, Booster, Ambassador, Mayor, media team | A tag. No extra commands (the mayor's powers are inside `/mayor` and `/veto`) |
| **Helper** | Mute (24 h at most), kick, warn, `/alts`, CoreProtect lookups, view inventory backups and graves |
| **Trial Mod** | Tempban, longer mutes, rollback and restore, look in inventories, give lost items back |
| **Mod** | Ban, IP ban, unban, vanish, `/tp`, work inside claims, turn someone's PvP off |
| **Sr. Mod** | End gate, event prizes (crate keys, trophies), broadcast, spectator, `/whitelist`, spawn house rentals (`/house evict`) |
| **Admin** | `/admin`, `/mayor admin`, creative, fly, give, money, time and weather, warps, edit claims, read command history, promote up to Sr. Mod. Lower staff can't punish an admin |
| **Head Manager** | Same as Admin |
| **Dev** | spark, TPS, plugin list and versions, spectator. No moderation, items or world editing |
| **Builder** | Creative, fly, WorldEdit, `/setwarp`, builds inside protected regions. Can't change or delete regions |
| **Owner** | Everything |

## Only the owner can

- Reset a password (`/authme unregister`). Anyone who can do that can reset the owner's and take the account.
- Give Admin, Head Manager or any rank by hand (`/lp ... parent add`), and `/sudo`.
- Change regions (`/rg`), run `/vetosetup`, `/showcase`, `/npc`, reload plugins, purge CoreProtect, stop the server.

Never use `/op`: it skips all of this.

## Spawn regions

`spawn/region_flags.py` writes them into the hub setup file; `/vetosetup hub` applies them.

| Region | What |
| --- | --- |
| `spawn` | The hub itself. Visitors can't build, open chests, use doors or touch item frames and armor stands (WorldGuard's default). On top: no PvP, fall damage, hunger or mob damage; no mob spawns or griefing mobs; no explosions, fire, flowing water or lava; no ender pearls or chorus fruit into closed rooms; no beds; nothing grows, melts or fades. Riding is allowed, or `/sleigh` would throw everyone off |
| `spawn-outer` | The same area from bedrock to the sky, priority -1. Visitors can't build over the hub or dig in from below |
| `house-<id>` | The room of a rented house, priority 10. Written by VetoCore, not by hand: the renter owns it, whoever they trust is a member |
| `house-<id>-door` | Its front door, priority 10. Anyone can open it |

## Changing something

- **New plugin with a player command:** add the command to `commands.yml` and its permission to `luckperms-setup.txt`. Until then only the owner can use it. To try one out first: `commands.extra.player` in `plugins/VetoCore/config.yml`.
- **On a running server:** `git pull`, stop, `configure.py`, start, then `/vetosetup ranks` in game as owner.
- **Test:** the "Install rehearsal" check on GitHub joins as every rank (`infra/setup/perms-test.cjs`) and fails if a rank sees one command too many or too few.
