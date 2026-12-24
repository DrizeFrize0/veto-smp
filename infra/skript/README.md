# Skript scripts

[Skript](https://github.com/SkriptLang/Skript) lets you add commands and features by writing simple `.sk` files, no Java needed. jado's choice for quick server features (Dec 2026).

`configure.py` copies everything in `infra/skript/veto/` to `plugins/Skript/scripts/veto/` on the server. Edit the files **here** and run configure.py (or copy the file over) and `/sk reload all`, or the next configure.py run puts the repo version back.

## Commands Skript owns

| Command | Script | Replaces |
| --- | --- | --- |
| `/rules` (`/serverrules`) | `veto/rules.sk` | EssentialsX `/rules` (turned off in `disabled-commands` by configure.py) |
| `/wave [player]`, `/dance`, `/cheer` | `veto/emotes.sk` | nothing. `/sit`, `/lay`, `/crawl`, `/spin` are GSit's |
| `/sleigh`, `/sleighmode` (staff) | `veto/sleigh.sk` | nothing |
| `/vetowelcome`, `/vetostreak` (console only) | `veto/welcome.sk` | nothing. AuthMe and VetoCore run them |

Add a row when a script takes over a command, and turn the old command off so the two don't fight.

## Scripts without a command

| Script | What it does | Change it |
| --- | --- | --- |
| `welcome.sk` | "Welcome back" title, chime and snow after logging in (the first visit has VetoCore's welcome instead), puff of snow on leaving, bells for the login streak, the mayor's entrance | texts in the file |
| `mob-coins.sk` | $2 for wild monsters, with a floating `+$2` | limits in `options:` at the top. Read the header before raising them: they are what stops mob farms |
| `tips.sk` | One tip in chat every 10 minutes | the list in the file. Keep it matching `info.txt` |

- The welcome waits for AuthMe's login. `configure.py` hooks it into `plugins/AuthMe/commands.yml` (`onLogin`).
- VetoCore pays the login streak. `configure.py` adds `vetostreak` to `quests.streak.commands`, which only plays the bells.
- The sleigh runs from 1 December to 10 January by itself. `/sleighmode off` stops it sooner.
- To switch a script off: `/sk disable veto/<file>.sk`. `/sleigh` is used by `tips.sk`, and `welcome.sk` by `emotes.sk`, so leave those two on and use `/sleighmode off`.

## Test

`infra/skript/test/scripts-test.cjs` joins a throwaway server with a bot and tries all of it. The "Install rehearsal" workflow runs it on every change here.

## Tips

- Test a script with `/sk reload veto/<file>.sk`. Errors show in chat with the line number.
- Bigger features (economy, menus, anything with a database) stay in VetoCore. Skript is for small, quick things.
- Files starting with `-` are disabled (Skript's own examples are named that way).
