# Skript scripts

[Skript](https://github.com/SkriptLang/Skript) lets you add commands and features by writing simple `.sk` files, no Java needed. jado's choice for quick server features (Dec 2026).

`configure.py` copies everything in `infra/skript/veto/` to `plugins/Skript/scripts/veto/` on the server. Edit the files **here** and run configure.py (or copy the file over) and `/sk reload all`, or the next configure.py run puts the repo version back.

## Commands Skript owns

| Command | Script | Replaces |
| --- | --- | --- |
| `/rules` (`/serverrules`) | `veto/rules.sk` | EssentialsX `/rules` (turned off in `disabled-commands` by configure.py) |

Add a row when a script takes over a command, and turn the old command off so the two don't fight.

## Tips

- Test a script with `/sk reload veto/<file>.sk`. Errors show in chat with the line number.
- Bigger features (economy, menus, anything with a database) stay in VetoCore. Skript is for small, quick things.
- Files starting with `-` are disabled (Skript's own examples are named that way).
