# Scoreboard and tab list (TAB plugin)

Matches the design in `brand/02-in-game/previews/scoreboard-in-world.png` and `tab-list.png`.

**Plugins needed:** [TAB](https://github.com/NEZNAMY/TAB/releases) and [PlaceholderAPI](https://hangar.papermc.io/HelpChat/PlaceholderAPI), then these PlaceholderAPI expansions in the console:

```
/papi ecloud download Vault
/papi ecloud download Player
/papi ecloud download Server
/papi ecloud download GriefPrevention
/papi reload
```

SimpleClans, GriefPrevention and VetoCore (`%vetocore_pvp%`, `%vetocore_combat%`, `%vetocore_event%`, `%vetocore_event_when%`, `%vetocore_season_days%`) register their own placeholders when PlaceholderAPI is installed. The names marked **VERIFY** below change between plugin versions: check each with `/papi parse me %placeholder%` before launch. A wrong one shows as raw text, and nothing breaks.

The icons (`\ue000`…) come from the Veto resource pack. Paste the lines below into `plugins/TAB/config.yml`, replacing the matching sections. TAB reads `&#RRGGBB` hex colours.

```yaml
header-footer:
  enabled: true
  header:
    - ""
    - "\ue202"
    - ""
    - "&#FFFFFF&lVETO SMP"
    - "&#BFE9FFSeason 1 &#4FA3D9· &#BFE9FF%vetocore_season_days% days left"
    - ""
  footer:
    - ""
    - "&#FFFFFFOnline &#4FC3F7%online%&#FFFFFF/%maxplayers%   &#FFFFFFPing &#4FC3F7%ping%ms"
    - "&#BFE9FFplay.vetosmp.net &#4FA3D9· &#BFE9FFdiscord.gg/Hdzr5E5dHb"
    - ""

scoreboard:
  enabled: true
  toggle-command: /sb
  remember-toggle-choice: true
  scoreboards:
    veto:
      title: "&#4FC3F7\ue002 &#FFFFFF&lVETO SMP"
      lines:
        - "&#0B3B66"
        - "\ue000 &#BFE9FFBalance &#FFFFFF%vault_eco_balance_formatted%"
        - "\ue002 &#BFE9FFClan &#FFFFFF%simpleclans_clan_name%"          # VERIFY
        - "\ue001 &#BFE9FFClaims &#FFFFFF%griefprevention_claims%"        # VERIFY
        - "\ue009 &#BFE9FFPvP &#FFFFFF%vetocore_pvp%"                    # VetoCore: ON / OFF / ⚔ 12s
        - "\ue009 &#BFE9FFBounty &#FFD54F$%vetocore_bounty%"              # VetoCore: money on your head
        - "\ue00a &#BFE9FFOnline &#FFFFFF%online%"
        - "\ue004 &#BFE9FF%vetocore_event% &#FFD54F%vetocore_event_when%"   # VetoCore: Treasure hunt · Sat 7 PM / in 2h 10m / LIVE
        - "&#BFE9FFSeason ends in &#FFFFFF%vetocore_season_days%d"   # VetoCore
        - "&#0B3B66 "
        - "&#4FC3F7play.vetosmp.net"

# Rank prefix in the tab list, from LuckPerms (see luckperms-setup.txt for the colours).
tablist-name-formatting:
  enabled: true
```

In `plugins/TAB/groups.yml`:

```yaml
_DEFAULT_:
  tabprefix: "%luckperms-prefix%"
  tabsuffix: "%luckperms-suffix%"
```

## Chat format (EssentialsX Chat)

In `plugins/Essentials/config.yml` under `chat:`:

```yaml
chat:
  format: '{PREFIX}{DISPLAYNAME}{SUFFIX}&#4FA3D9 » &f{MESSAGE}'
```

Result: `<OWNER badge> Nulyx <FOUNDER badge> » hello`. The badges are pictures from the resource pack (`\ue100`-`\ue10d`, see `resourcepack/README.md`).

## Menus

VetoCore's `/menu` uses the ice-blue chest background from the pack once `menus.pack-backgrounds: true` is set in `plugins/VetoCore/config.yml`. Turn it on only when the pack is required (after vetosmp.net is live).

## Quick icon cheat sheet

`\ue000` coin · `\ue001` claim flag · `\ue002` clan shield · `\ue003` vote · `\ue004` event star · `\ue005` home · `\ue006` shop · `\ue007` warning · `\ue008` heart · `\ue009` skull · `\ue00a` player head · `\ue202` Veto logo (tab header)
