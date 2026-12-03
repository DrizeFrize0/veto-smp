# Plugins to download by hand

The install script downloads 12 plugins from Modrinth automatically. These ones need a manual download, because they're not on Modrinth or the script can't be sure of the right page.

**Rule for every plugin:** pick the newest release that lists the Minecraft version the server runs (shown by `/version`). Avoid "dev", "beta" or "snapshot" builds. Download only from the official pages below, never from re-upload sites. They're the number one way servers get backdoored.

| Plugin | Where | Which file | Free? |
| --- | --- | --- | --- |
| EssentialsX Chat | essentialsx.net → Downloads | `EssentialsXChat-<version>.jar` (same version as EssentialsX) | Yes |
| EssentialsX Spawn | essentialsx.net → Downloads | `EssentialsXSpawn-<version>.jar` | Yes |
| LibreLogin | github.com/kyngs/LibreLogin → Releases | `LibreLogin.jar` from the latest release | Yes |
| GriefPrevention | github.com/GriefPrevention/GriefPrevention → Releases | `GriefPrevention.jar` | Yes |
| SimpleClans | spigotmc.org → search "SimpleClans" | Download button on the plugin page | Yes |
| PvPManager | spigotmc.org → search "PvPManager" (the free "Lite" one) | Download button | Yes |
| AdvancedBan | spigotmc.org → search "AdvancedBan" | Download button | Yes |
| AltDetector | spigotmc.org → search "AltDetector" | Download button | Yes |
| AntiVPN | spigotmc.org → search "AntiVPN" | Pick one updated in the last 6 months with good reviews | Yes |
| TAB (scoreboard + tab list) | github.com/NEZNAMY/TAB → Releases | `TAB.v<version>.jar` | Yes |
| PlaceholderAPI | hangar.papermc.io → HelpChat/PlaceholderAPI | Latest release | Yes |
| NuVotifier | github.com/NuVotifier/NuVotifier → Releases | `nuvotifier.jar` (universal) | Yes |
| VetoCore | github.com/DrizeFrize0/veto-smp → Actions → "VetoCore" run on `main` → Artifacts | `VetoCore` zip, unzip, use the jar | Ours |

## How they get onto the server

When we do the server setup (week 2), I'll download these through your laptop connection and copy them to the VM. You don't have to do anything except be connected. If any page needs a login or a captcha, I'll ask you to click the download, and you just drop the file in the folder I name.

## After installing

1. Restart the server (`sudo systemctl restart vetosmp`).
2. Type `/plugins` in the console. Everything should be green. Red means that plugin failed to load: check `logs/latest.log` for its name.
3. Configure them with `infra/server/plugin-settings.md`.
