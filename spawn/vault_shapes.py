"""Block states the game works out by itself when a player builds, but a pasted schematic has to spell out:
stair corners, and which way fences and iron bars join up. Plus the checks for broken pieces that go with them.
"""
import re

SIDES = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
BACK = {"north": "south", "south": "north", "west": "east", "east": "west"}
LEFT = {"north": "west", "west": "south", "south": "east", "east": "north"}                    # a quarter turn to the left
THIN = ("carpet", "candle", "potted", "lantern", "torch", "ladder", "chain", "pressure_plate", "door", "slab", "stairs", "fence", "iron_bars", "glass_pane",
        "_bed", "bell", "lectern", "cake", "campfire", "cauldron", "chest", "anvil", "grindstone", "water", "light[", "enchanting_table", "banner", "amethyst_cluster",
        "brewing_stand", "leaves", "_wall", "end_rod", "stonecutter", "pointed_dripstone", "button", "poppy", "cornflower", "allium", "tulip", "azalea", "composter", "hopper")
ON_FLOOR = ("candle", "potted", "pressure_plate", "cake", "poppy", "cornflower", "allium", "tulip", "torch", "bell[attachment=floor")


def split(block):
    name, _, props = block.partition("[")
    return name, dict(p.split("=") for p in props.rstrip("]").split(",") if p)


def full(block):
    """A whole solid block: things can stand on it, hang from it and join to it."""
    return block not in ("air", "lava") and (block in ("sea_lantern", "chiseled_bookshelf", "white_stained_glass") or not any(k in block for k in THIN))


def joins(a, c):
    """Does fence, bar or pane a reach out to its neighbour c?"""
    kind = "fence" if a.endswith("_fence") else "bars"
    other = split(c)[0]
    if kind == "fence" and other.endswith("_fence") or kind == "bars" and (other == "iron_bars" or other.endswith("glass_pane")):
        return True
    return full(c) and not other.endswith("leaves")


def corner(b, x, y, z, props):
    face, half = props["facing"], props.get("half", "bottom")

    def look(side):
        dx, dz = SIDES[side]
        name, p = split(b.get(x + dx, y, z + dz))
        return p["facing"] if name.endswith("_stairs") and p.get("half", "bottom") == half else None

    behind, front = look(face), look(BACK[face])
    if behind and behind not in (face, BACK[face]) and look(BACK[behind]) != face:
        return "outer_left" if behind == LEFT[face] else "outer_right"
    if front and front not in (face, BACK[face]) and look(front) != face:
        return "inner_left" if front == LEFT[face] else "inner_right"
    return "straight"


def settle(b, box):
    """Joins every fence and bar and turns every stair corner inside the box (x0, y0, z0, x1, y1, z1)."""
    todo = []
    for x, y, z in cells(b, box):
        block = b.get(x, y, z)
        name, props = split(block)
        if name.endswith("_stairs"):
            shape = corner(b, x, y, z, props)
            new = f"{name}[facing={props['facing']},half={props.get('half', 'bottom')},shape={shape}]"
        elif name.endswith("_fence") or name == "iron_bars" or name.endswith("glass_pane"):
            arms = [f"{s}=true" for s, (dx, dz) in SIDES.items() if joins(name, b.get(x + dx, y, z + dz))]
            new = name + (f"[{','.join(arms)}]" if arms else "")
        else:
            continue
        if new != block:
            todo.append((x, y, z, new))
    for x, y, z, new in todo:
        b.put(x, y, z, new)


def cells(b, box):
    x0, y0, z0, x1, y1, z1 = box
    x0, y0, z0, x1, y1, z1 = max(x0, b.X0), max(y0, b.Y0), max(z0, b.Z0), min(x1, b.X1), min(y1, b.Y1), min(z1, b.Z1)
    part = b.grid[x0 - b.X0:x1 - b.X0 + 1, y0 - b.Y0:y1 - b.Y0 + 1, z0 - b.Z0:z1 - b.Z0 + 1]
    for i, j, k in zip(*part.nonzero()):
        yield int(i) + x0, int(j) + y0, int(k) + z0


def broken(b, box):
    """Everything in the box that would look wrong or pop off: floating pieces, lamps on nothing, half beds, half doors."""
    out = []
    here = {p for p in cells(b, box) if not b.get(*p).startswith("light[")}
    for x, y, z in here:
        block = b.get(x, y, z)
        name, props = split(block)
        under, over = b.get(x, y - 1, z), b.get(x, y + 1, z)
        top = full(under) or "slab[type=top" in under or "half=top" in under
        why = None
        if name.endswith("_carpet") and under == "air":
            why = "lies on nothing"
        elif "hanging=true" in block and not (full(over) or "chain" in over or "_fence" in over or "slab" in over or "half=top" in over):
            why = f"hangs from {over}"
        elif name.endswith("lantern") and name != "sea_lantern" and "hanging" not in block and not (top or "_fence" in under or "_wall" in under or "slab[type=bottom" in under):
            why = f"stands on {under}"
        elif name == "iron_chain" and not (full(over) or "chain" in over or "_fence" in over or "slab" in over):
            why = f"hangs from {over}"
        elif (block.startswith(ON_FLOOR) or name.endswith("candle")) and "wall_torch" not in name and not (top or "_fence" in under or "slab" in under and name.startswith("potted")):
            why = f"stands on {under}"
        elif name in ("ladder", "wall_torch") or name.endswith("wall_banner"):
            dx, dz = SIDES[BACK[props["facing"]]]
            if not full(b.get(x + dx, y, z + dz)):
                why = f"is stuck to {b.get(x + dx, y, z + dz)}"
        elif name.endswith("_bed"):
            dx, dz = SIDES[props["facing"] if props["part"] == "foot" else BACK[props["facing"]]]
            if split(b.get(x + dx, y, z + dz))[0] != name:
                why = "is half a bed"
        elif name.endswith("_door"):
            if split(over if props["half"] == "lower" else under)[0] != name:
                why = "is half a door"
        if why:
            out.append(f"{name} at ({x}, {y}, {z}) {why}")
        if name.endswith("_stairs"):
            shape = corner(b, x, y, z, props)
            if props.get("shape", "straight") != shape:
                out.append(f"{name} at ({x}, {y}, {z}) should be {shape}")
        if name.endswith("_fence") or name == "iron_bars":
            want = {s for s, (dx, dz) in SIDES.items() if joins(name, b.get(x + dx, y, z + dz))}
            if want != set(re.findall(r"(\w+)=true", block)):
                out.append(f"{name} at ({x}, {y}, {z}) doesn't join its neighbours")
    # pieces that touch nothing: walk from the edge of the box through solid blocks
    x0, y0, z0, x1, y1, z1 = box
    todo = [p for p in here if p[0] in (x0, x1) or p[1] in (y0, y1) or p[2] in (z0, z1)]
    held = set(todo)
    while todo:
        x, y, z = todo.pop()
        for q in ((x + 1, y, z), (x - 1, y, z), (x, y + 1, z), (x, y - 1, z), (x, y, z + 1), (x, y, z - 1)):
            if q in here and q not in held:
                held.add(q)
                todo.append(q)
    loose = sorted(here - held)
    if loose:
        out.append(f"{len(loose)} blocks float in the air, first {b.get(*loose[0])} at {loose[0]}")
    return out
