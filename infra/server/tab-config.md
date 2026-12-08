# Scoreboard and tab list (TAB plugin)

**Plugins needed:** [TAB](https://github.com/NEZNAMY/TAB/releases) and [PlaceholderAPI](https://hangar.papermc.io/HelpChat/PlaceholderAPI), then these PlaceholderAPI expansions in the console:

```
/papi ecloud download Vault
/papi ecloud download Player
/papi ecloud download Server
/papi ecloud download GriefPrevention
/papi reload
```

GriefPrevention and VetoCore (incl. `%vetocore_clan%`, `%vetocore_clan_tag%`) (`%vetocore_pvp%`, `%vetocore_combat%`, `%vetocore_event%`, `%vetocore_event_when%`, `%vetocore_season_days%`) register their own placeholders when PlaceholderAPI is installed. Check any placeholder with `/papi parse me %placeholder%` before launch. A wrong one shows as raw text, and nothing breaks.

**The Veto layout is in [`tab/veto-hud.yml`](tab/veto-hud.yml)** and `infra/setup/configure.py` copies its
`header-footer` and `scoreboard` sections into `plugins/TAB/config.yml` (it keeps a `.veto-backup`). The
pictures come from the resource pack (`resourcepack/hud.py`): a framed scoreboard panel with a VETO SMP sign,
a tab list banner and a strip of lights. Christmas from 1 December to 10 January, plain winter after, by
itself (VetoCore `hud.theme: auto`; set `christmas` or `winter` to force one).

What the board shows: coins, playtime, PvP; mayor, vetoes left, this week's rule, next election; the
weekly event and the Christmas (or season) countdown. The mayor lines need the mayor system (VetoCore with
`town/`); until it's installed they show the raw `%vetocore_mayor_short%` text.

VetoCore placeholders used here: `%vetocore_hud_board%`, `%vetocore_hud_tab%`, `%vetocore_hud_tab_footer%`,
`%vetocore_hud_holiday%`, `%vetocore_hud_holiday_icon%`, `%vetocore_playtime%`, and `_short` on the end of any
VetoCore placeholder to cut it to `hud.max-chars` letters (15).

## Rules for editing the scoreboard

- Exactly 14 lines, because the panel picture is drawn for 14. Blank line = `""`.
- Never a line that is only a placeholder: TAB hides it when it's empty and everything below moves up.
- Keep each line short (about 22 letters, 124 px). A longer line makes Minecraft's box wider than the panel.
- Score numbers: hidden on 1.20.3+ clients. Players on older clients through ViaVersion see red numbers.

## Checking it in game

1. `python3 infra/setup/configure.py ~/vetosmp` with the server stopped, then start it.
2. Join, look at the sidebar. The text should be bright on the navy panel and the sign should sit on top.
3. If text looks faded (the panel drew over it), set `PANEL_ALPHA = 0` in `resourcepack/hud.py`, rebuild the
   pack and update `resource-pack-sha1`. If the panel is a few pixels off, tell Claude which way.

LuckPerms rank badges in the tab list stay as they were:

```yaml
# plugins/TAB/groups.yml
_DEFAULT_:
  tabprefix: "%luckperms-prefix%"
  tabsuffix: "%luckperms-suffix%"
```
