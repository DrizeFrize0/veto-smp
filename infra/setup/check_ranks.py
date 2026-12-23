#!/usr/bin/env python3
"""Checks that luckperms-setup.txt really arrived in LuckPerms: compares it with an export.

    python3 infra/setup/check_ranks.py infra/server/luckperms-setup.txt ~/vetosmp/plugins/LuckPerms/<name>.json.gz

Make the export in the console: lp export <name> --without-users. Exit code 1 if anything is missing.
"""
from __future__ import annotations

import gzip
import json
import re
import sys


def wanted_nodes(commands: str) -> dict[str, set[str]]:
    """group -> the nodes the command file gives it (permissions, parents, weight). Prefixes and meta aren't checked."""
    groups: dict[str, set[str]] = {}
    for line in commands.splitlines():
        line = line.strip()
        if m := re.fullmatch(r"lp creategroup (\S+)", line):
            groups.setdefault(m[1], set())
        elif m := re.fullmatch(r"lp group (\S+) permission set (\S+) true", line):
            groups.setdefault(m[1], set()).add(m[2].lower())
        elif m := re.fullmatch(r"lp group (\S+) parent add (\S+)", line):
            groups.setdefault(m[1], set()).add(f"group.{m[2]}")
        elif m := re.fullmatch(r"lp group (\S+) setweight (\d+)", line):
            groups.setdefault(m[1], set()).add(f"weight.{m[2]}")
    return groups


def exported_nodes(export: dict) -> dict[str, set[str]]:
    return {name: {n["key"].lower() for n in data.get("nodes", []) if n.get("value", True)}
            for name, data in export.get("groups", {}).items()}


def missing(commands: str, export: dict) -> list[str]:
    have = exported_nodes(export)
    out = []
    for group, nodes in wanted_nodes(commands).items():
        if group not in have:
            out.append(f"group {group} doesn't exist")
            continue
        out += [f"{group}: {node}" for node in sorted(nodes - have[group])]
    return out


def main(argv: list[str]) -> int:
    if len(argv) != 2:
        print(__doc__)
        return 2
    with open(argv[0], encoding="utf-8") as f:
        commands = f.read()
    with gzip.open(argv[1], "rt", encoding="utf-8") as f:
        export = json.load(f)
    gaps = missing(commands, export)
    for gap in gaps:
        print(f"    MISSING  {gap}")
    wanted = wanted_nodes(commands)
    print(f"    {len(wanted)} ranks, {sum(map(len, wanted.values()))} settings checked, {len(gaps)} missing")
    return 1 if gaps else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
