#!/usr/bin/env python3
"""Checks that luckperms-setup.txt really arrived in LuckPerms: compares it with an export.

    python3 infra/setup/check_ranks.py infra/server/luckperms-setup.txt ~/vetosmp/plugins/LuckPerms/<name>.json.gz

Make the export in the console: lp export <name> --without-users. Exit code 1 if anything is missing, or if a rank
has a permission or parent that isn't in the file (someone added it by hand, or it's left over from an old setup).
"""
from __future__ import annotations

import gzip
import json
import re
import sys

# Nodes that aren't powers: how a rank looks and sorts.
NOT_POWERS = ("prefix.", "suffix.", "meta.", "weight.", "displayname.")


def wanted_nodes(commands: str) -> dict[str, dict[str, bool]]:
    """group -> node -> True or False (denied): permissions, parents, weight. Prefixes and meta aren't checked."""
    groups: dict[str, dict[str, bool]] = {}
    for line in commands.splitlines():
        line = line.strip()
        if m := re.fullmatch(r"lp creategroup (\S+)", line):
            groups.setdefault(m[1], {})
        elif m := re.fullmatch(r"lp group (\S+) permission set (\S+) (true|false)", line):
            groups.setdefault(m[1], {})[m[2].lower()] = m[3] == "true"
        elif m := re.fullmatch(r"lp group (\S+) parent add (\S+)", line):
            groups.setdefault(m[1], {})[f"group.{m[2]}"] = True
        elif m := re.fullmatch(r"lp group (\S+) setweight (\d+)", line):
            groups.setdefault(m[1], {})[f"weight.{m[2]}"] = True
    return groups


def exported_nodes(export: dict) -> dict[str, dict[str, bool]]:
    return {name: {n["key"].lower(): n.get("value", True) for n in data.get("nodes", [])}
            for name, data in export.get("groups", {}).items()}


def problems(commands: str, export: dict) -> list[str]:
    have = exported_nodes(export)
    out = []
    for group, nodes in wanted_nodes(commands).items():
        if group not in have:
            out.append(f"MISSING  group {group} doesn't exist")
            continue
        out += [f"MISSING  {group}: {node}{'' if value else ' (denied)'}" for node, value in sorted(nodes.items())
                if have[group].get(node) != value]
        out += [f"EXTRA    {group}: {node}" for node in sorted(have[group])
                if node not in nodes and not node.startswith(NOT_POWERS)]
    return out


def main(argv: list[str]) -> int:
    if len(argv) != 2:
        print(__doc__)
        return 2
    with open(argv[0], encoding="utf-8") as f:
        commands = f.read()
    with gzip.open(argv[1], "rt", encoding="utf-8") as f:
        export = json.load(f)
    gaps = problems(commands, export)
    for gap in gaps:
        print(f"    {gap}")
    wanted = wanted_nodes(commands)
    print(f"    {len(wanted)} ranks, {sum(map(len, wanted.values()))} settings checked, {len(gaps)} wrong")
    return 1 if gaps else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
