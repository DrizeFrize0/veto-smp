# Plugins to download by hand

The install script downloads almost everything: the Modrinth plugins, EssentialsX (Chat, Spawn), TAB and NuVotifier from GitHub releases, PlaceholderAPI from Hangar, and VetoCore from this repo's `vetocore-latest` release. PvPManager, AntiVPN, AltDetector and AdvancedBan aren't needed any more: VetoCore does PvP toggle, VPN blocking, alt alerts and warnings itself, and EssentialsX does bans. SimpleClans was dropped (clans are in VetoCore). Only Vulcan (paid) still needs a manual download, because SpigotMC pages need a browser.

**Rule for every plugin:** pick the newest release that lists the Minecraft version the server runs (shown by `/version`). Avoid "dev", "beta" or "snapshot" builds. Download only from the official pages below, never from re-upload sites. They're the number one way servers get backdoored.

| Plugin | Where | Which file | Free? |
| --- | --- | --- | --- |
| Vulcan (anti-cheat) | [SpigotMC](https://www.spigotmc.org/resources/83626/), logged in with the account that bought it | The newest one. The Pi runs 2.9.7.30 on 26.3 without errors | Paid (you own it) |

## How they get onto the server

Download Vulcan on your laptop, then in PowerShell: `scp Vulcan*.jar ubuntu@<VPS IP>:~/vetosmp/plugins/`

## After installing

1. Restart the server (`sudo systemctl restart vetosmp`).
2. Type `/plugins` in the console. Everything should be green. Red means that plugin failed to load: check `logs/latest.log` for its name.
3. Configure them with `infra/server/plugin-settings.md`.
