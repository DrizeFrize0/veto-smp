# Plugins to download by hand

The install script downloads almost everything: the Modrinth plugins, EssentialsX (Chat, Spawn), TAB and NuVotifier from GitHub releases, PlaceholderAPI from Hangar, and VetoCore from this repo's `vetocore-latest` release. PvPManager, AntiVPN, AltDetector and AdvancedBan aren't needed any more: VetoCore does PvP toggle, VPN blocking, alt alerts and warnings itself, and EssentialsX does bans. SimpleClans was dropped (clans are in VetoCore). Only Vulcan (paid) still needs a manual download, because SpigotMC pages need a browser.

**Rule for every plugin:** pick the newest release that lists the Minecraft version the server runs (shown by `/version`). Avoid "dev", "beta" or "snapshot" builds. Download only from the official pages below, never from re-upload sites. They're the number one way servers get backdoored.

| Plugin | Where | Which file | Free? |
| --- | --- | --- | --- |
| Vulcan (anti-cheat) | [SpigotMC](https://www.spigotmc.org/resources/83626/), logged in with the account that bought it | The newest one. Works on 26.3, see below | Paid (you own it) |

## How they get onto the server

The first time, you upload Vulcan in step 2 of `docs/vps-install.md`. For a newer version later, download it, then in PowerShell:

```powershell
$jar = (Get-ChildItem ~\Downloads\Vulcan*.jar | Sort-Object LastWriteTime | Select-Object -Last 1).FullName
scp $jar "ubuntu@<VPS IP>:vetosmp/plugins/"
```

Then delete the old Vulcan jar on the server. install.sh doesn't touch Vulcan.

## Vulcan and Minecraft 26.3 (checked 24 Dec 2026)

**Supported.** The SpigotMC listing says "1.8 - 26.4", and the Pi has run Vulcan 2.9.7.30 on 26.3 without errors (23 Dec).
Not checked: the newest version number. SpigotMC blocks automated visits, so look at it when you download.

## After installing

1. Restart the server (`sudo systemctl restart vetosmp`).
2. Type `/plugins` in the console. Everything should be green. Red means that plugin failed to load: check `logs/latest.log` for its name.
3. Configure them with `infra/server/plugin-settings.md`.
