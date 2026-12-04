# Plugins to download by hand

The install script downloads almost everything: the Modrinth plugins, EssentialsX (Chat, Spawn), GriefPrevention, TAB and NuVotifier from GitHub releases, PlaceholderAPI from Hangar, and VetoCore from this repo's `vetocore-latest` release. PvPManager, AntiVPN and AltDetector aren't needed any more: VetoCore 0.4 does PvP toggle, VPN blocking and alt alerts itself. Only these two still need a manual download, because SpigotMC pages need a browser.

**Rule for every plugin:** pick the newest release that lists the Minecraft version the server runs (shown by `/version`). Avoid "dev", "beta" or "snapshot" builds. Download only from the official pages below, never from re-upload sites. They're the number one way servers get backdoored.

| Plugin | Where | Which file | Free? |
| --- | --- | --- | --- |
| SimpleClans | spigotmc.org → search "SimpleClans" | Download button on the plugin page | Yes |
| AdvancedBan | spigotmc.org → search "AdvancedBan" | Download button | Yes |

## How they get onto the server

When we do the server setup (week 2), I'll download these through your laptop connection and copy them to the VM. You don't have to do anything except be connected. If any page needs a login or a captcha, I'll ask you to click the download, and you just drop the file in the folder I name.

## After installing

1. Restart the server (`sudo systemctl restart vetosmp`).
2. Type `/plugins` in the console. Everything should be green. Red means that plugin failed to load: check `logs/latest.log` for its name.
3. Configure them with `infra/server/plugin-settings.md`.
