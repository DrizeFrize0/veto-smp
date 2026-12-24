"""The Capitol (the mayor's mansion) in the Frost Vault: facade, two grand staircases, ten rooms and an archive.

Called by build_frost_vault.py, never on its own. build(b) gets that module and draws into its grid.

Heights: standing height is F1, F2 and F3, every room is 9 high. The hall is x -10..10, open from the ground floor to
the ceiling of the first. The two staircases sit on its side walls and are stacked, clear of every door.

Side rooms are drawn in their own coordinates, the same on both sides of the hall (see Room):
    a   1..15   from the hall outwards        h   0..8   up from the floor        d   1..19   from the front wall back
"""
ZF = -78                                                    # the front wall stands one behind this
F1, F2, F3 = 3, 14, 25
CLASHES = []                                                # furniture that was put on top of something else
FLIP = {"north": "south", "south": "north", "east": "west", "west": "east"}
WEST_WALL, EAST_WALL = -90, 90                              # yaw of text on that wall, facing the room
NAVY = "#C00B2A4A"
b = None


def solid(x0, y0, z0, x1, y1, z1, block):
    b.fill(x0, y0, z0, x1, y1, z1, block)


def item(x, y, z, block, where=""):
    """Furniture: only ever goes into air. Anything else is a mistake that check() reports."""
    old = b.get(x, y, z)
    if old != "air":
        CLASHES.append(f"{where or 'capitol'}: {block} on top of {old} at ({x}, {y}, {z})")
    b.put(x, y, z, block)


class Room:
    """One side room. s is -1 (west of the hall) or 1 (east). {in} points to the hall, {out} away from it."""

    def __init__(self, name, s, floor):
        self.name, self.s, self.y = name, s, floor
        self.to = {"{in}": "west" if s > 0 else "east", "{out}": "east" if s > 0 else "west"}

    def xyz(self, a, h, d):
        return self.s * (12 + a), self.y + h, ZF - 2 - d

    def words(self, block):
        for k, v in self.to.items():
            block = block.replace(k, v)
        return block

    def put(self, a, h, d, block):
        item(*self.xyz(a, h, d), self.words(block), self.name)

    def row(self, a0, h0, d0, a1, h1, d1, block):
        for a in range(a0, a1 + 1):
            for h in range(h0, h1 + 1):
                for d in range(d0, d1 + 1):
                    self.put(a, h, d, block)

    def build(self, a0, h0, d0, a1, h1, d1, block):
        """Walls and floors: replaces what is there."""
        solid(*self.xyz(a0, h0, d0), *self.xyz(a1, h1, d1), self.words(block))

    def shell(self, floor, border, paper, base="dark_oak_planks", rail="stripped_dark_oak_log", pilaster="quartz_pillar[axis=y]",
              cornice="smooth_quartz", ceiling="spruce_planks", beam="stripped_dark_oak_log", windows=7, bays=(5, 15)):
        """Panelled walls with pilasters, a moulding under the ceiling and a beamed ceiling."""
        self.build(0, 0, 0, 19, 8, 20, paper)
        for a0, d0, a1, d1, axis in ((0, 0, 0, 20, "z"), (16, 0, 16, 20, "z"), (0, 0, 16, 0, "x"), (0, 20, 16, 20, "x")):
            self.build(a0, 0, d0, a1, 1, d1, base)
            self.build(a0, 2, d0, a1, 2, d1, f"{rail}[axis={axis}]")
        self.build(1, 0, 1, 15, 8, 19, "air")
        self.build(1, -1, 1, 15, -1, 19, border)
        self.build(2, -1, 2, 14, -1, 18, floor)
        self.build(1, 9, 1, 15, 9, 19, ceiling)
        for a in (3, 11):                                                     # deep window bays
            self.build(a, 2, 0, a + 2, windows, 0, "air")
            self.build(a, 1, 0, a + 2, 1, 0, "smooth_quartz")
        self.build(-1, 0, 2, 0, 3, 4, "air")                                    # the door to the hall
        self.build(-1, -1, 2, 0, -1, 4, border)
        for d in (1, 5):
            self.build(-1, 0, d, 0, 4, d, "dark_oak_log[axis=y]")
        self.build(-1, 4, 2, 0, 4, 4, "stripped_dark_oak_log[axis=z]")
        for d in range(1, 20):                                                  # moulding
            self.build(1, 8, d, 1, 8, d, f"{cornice}_stairs[facing={{in}},half=top]")
            self.build(15, 8, d, 15, 8, d, f"{cornice}_stairs[facing={{out}},half=top]")
        for a in range(2, 15):
            self.build(a, 8, 1, a, 8, 1, f"{cornice}_stairs[facing=south,half=top]")
            self.build(a, 8, 19, a, 8, 19, f"{cornice}_stairs[facing=north,half=top]")
        for d in bays:
            self.build(2, 8, d, 14, 8, d, f"{beam}[axis=x]")
            if pilaster:
                for a in (1, 15):
                    if (a, d) != (1, 5):                                        # the door frame is there already
                        self.build(a, 0, d, a, 0, d, "polished_deepslate")
                        self.build(a, 1, d, a, 7, d, pilaster)
        for a in (5, 11):
            for d in range(2, 19):
                if d not in bays:
                    self.build(a, 8, d, a, 8, d, f"{beam}[axis=z]")

    def rug(self, a0, d0, a1, d1, colour, edge=None):
        for a in range(a0, a1 + 1):
            for d in range(d0, d1 + 1):
                rim = a in (a0, a1) or d in (d0, d1)
                self.put(a, 0, d, f"{edge if edge and rim else colour}_carpet")

    def lamp(self, a, d, chain=2, r=0, light="lantern"):
        """Hangs from the ceiling. r > 0: a chandelier with arms that long."""
        chandelier(*(self.xyz(a, 8, d)), chain, r, self.name, light)

    def curtains(self, colour, top=7):
        for a in (2, 6, 10, 14):
            self.row(a, 0, 1, a, top, 1, f"{colour}_wool")
        for a in (3, 11):
            self.row(a, top, 1, a + 2, top, 1, f"{colour}_wool")

    def plaque(self, key, a, h, d, lines, yaw=0, **opt):
        x, y, z = self.s * (12 + a) + .5, self.y + h, ZF - 2 - d + .5
        text(key, x, y, z, yaw, lines, **opt)


def chandelier(x, y, z, chain, r, where="hall", light="lantern"):
    for k in range(chain):
        item(x, y - k, z, "iron_chain[axis=y]", where)
    y -= chain
    if not r:
        item(x, y, z, f"{light}[hanging=true]", where)
        return
    item(x, y, z, "dark_oak_fence", where)
    item(x, y - 1, z, f"{light}[hanging=true]", where)
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        for k in range(1, r + 1):
            item(x + dx * k, y, z + dz * k, "dark_oak_fence", where)
        item(x + dx * r, y - 1, z + dz * r, f"{light}[hanging=true]", where)
        item(x + dx * r, y + 1, z + dz * r, "white_candle[candles=1,lit=true]", where)


# --- holograms: one look for the whole building --------------------------------------------------------------------
def text(key, x, y, z, yaw, lines, scale=1., width=240, view=24, plate=True, **opt):
    b.show(f"room_{key}", "text", x, y, z, yaw=yaw, text=lines, scale=scale, width=width, view_exact=view,
           background=NAVY if plate else "#00000000", shadow=True, **opt)


def title(name, *under, gold="<#FFD54F>"):
    """Gold name, a thin ice-blue line, then white text."""
    return [f"  {gold}<b>{name}</b>  ", "<#4FC3F7>" + "─" * max(8, round(len(name) * .8)), *(f" <white>{u} " for u in under)]


def door_sign(key, s, floor, name, under):
    """A framed board over the door to a side room, on the hall side."""
    x, z = s * 11, ZF - 5
    solid(x, floor + 5, z - 3, x, floor + 7, z + 3, "stripped_dark_oak_log[axis=z]")
    solid(x, floor + 6, z - 2, x, floor + 6, z + 2, "polished_blackstone")
    face = x - .03 if s > 0 else x + 1.03
    yaw = EAST_WALL if s > 0 else WEST_WALL
    text(f"door_{key}", face, floor + 6.1, z + .5, yaw, [f"<#FFD54F><b>{name}</b>", f"<#BFE9FF>{under}"], scale=1.35, width=200, view=32, plate=False)


CREST = ("..G.G.G..", "..GGGGG..", "II.....RR", ".II...RR.", "..II.RR..", "...IRR...")
CREST_BLOCKS = {"G": "gold_block", "I": "light_blue_concrete", "R": "blue_concrete"}


# --- the building --------------------------------------------------------------------------------------------------
def shell():
    zb = ZF - 23
    solid(-34, 0, ZF, 34, 50, -60, "air")
    d = (abs(b.GX) <= 36) & (b.GZ >= ZF) & (b.GZ < -50) & (b.grid[:, 1 - b.Y0, :] == 0)
    b.layer(d, -1, "calcite", "polished_diorite", "calcite")
    solid(-33, -1, zb - 1, 33, 40, ZF - 1, "calcite")
    for y in (F1, F2, F3):
        solid(-10, y, zb + 2, 10, y + 8, ZF - 2, "air")
        solid(-10, y + 9, zb + 2, 10, y + 9, ZF - 2, "spruce_planks")
        solid(-10, y - 1, zb + 2, 10, y - 1, ZF - 2, "dark_oak_planks" if y != F1 else "polished_diorite")
        for x in (-11, 11):                                                    # hall walls: plinth, rail, quartz
            solid(x, y, zb + 2, x, y + 8, ZF - 2, "quartz_bricks")
            solid(x, y, zb + 2, x, y, ZF - 2, "polished_deepslate")
        solid(-10, y, zb + 1, 10, y + 8, zb + 1, "quartz_bricks")
        solid(-10, y, zb + 1, 10, y, zb + 1, "polished_deepslate")


def stairs():
    """Two flights on each side wall, one above the other. x 8..10 is the flight, x 7 its stone banister."""
    for s in (-1, 1):
        xs = sorted((s * 8, s * 10))
        for y, top in ((F1, F2), (F2, F3)):
            solid(xs[0], top - 2, ZF - 18, xs[1], top - 1, ZF - 9, "air")
        for y, top in ((F1, F2), (F2, F3)):
            for i in range(11):
                z = ZF - 8 - i
                solid(xs[0], y + i, z, xs[1], y + i, z, "smooth_quartz_stairs[facing=north]")
                solid(s * 9, y + i, z, s * 9, y + i, z, "red_nether_brick_stairs[facing=north]")           # the runner
                if y == F1 and i:
                    solid(xs[0], y, z, xs[1], y + i - 1, z, "smooth_quartz")
                elif i:
                    solid(xs[0], y + i - 1, z, xs[1], y + i - 1, z, "smooth_quartz_stairs[facing=south,half=top]")
                high = min(y + i, top - 3)
                solid(s * 7, y, z, s * 7, high, z, "smooth_quartz")
                if high > y + 2:                                                                        # a panel in the big blank side
                    solid(s * 7, y + 1, z, s * 7, high - 1, z, "quartz_bricks")
                solid(s * 7, y, z, s * 7, y, z, "polished_deepslate")
                if y + i + 1 < top - 2:
                    solid(s * 7, y + i + 1, z, s * 7, y + i + 1, z, "smooth_quartz_stairs[facing=north]")
            solid(s * 7, y, ZF - 7, s * 7, y + 1, ZF - 7, "smooth_quartz")                              # newel post
            item(s * 7, y + 2, ZF - 7, "lantern")
        solid(xs[0], F3, ZF - 8, xs[1], F3, ZF - 8, "dark_oak_fence")


def hall():
    zb = ZF - 22                                                               # the back wall
    # marble: a dark frame, light tiles, a dark diamond under each lamp
    for x in range(-10, 11):
        for z in range(zb + 1, ZF - 1):
            if b.get(x, F1 - 1, z) == "polished_diorite":
                edge = abs(x) in (2, 6) or (abs(x) == 10 and z > ZF - 8) or z == ZF - 2
                b.put(x, F1 - 1, z, "polished_blackstone" if edge else "calcite" if (x + z) % 2 else "polished_diorite")
    # the opening in the first floor, and four columns that carry it
    solid(-3, F2 - 2, ZF - 15, 3, F2 - 1, ZF - 7, "air")
    for x in (-4, 4):
        solid(x, F2 - 2, ZF - 16, x, F2 - 1, ZF - 6, "smooth_quartz")
        for z in (ZF - 6, ZF - 16):
            for y in (F1, F2):
                solid(x, y, z, x, y + 8, z, "quartz_pillar[axis=y]")
                for q in (y, y + 8):
                    b.put(x, q, z, "gold_block")
                for dx, dz, f in ((1, 0, "west"), (-1, 0, "east"), (0, 1, "north"), (0, -1, "south")):
                    item(x + dx, y + 8, z + dz, f"smooth_quartz_stairs[facing={f},half=top]", "hall")
        for z in range(ZF - 15, ZF - 6):
            item(x, F2, z, "dark_oak_fence", "gallery")
    for z in (ZF - 6, ZF - 16):
        solid(-3, F2 - 2, z, 3, F2 - 1, z, "smooth_quartz")
        for x in range(-3, 4):
            item(x, F2, z, "dark_oak_fence", "gallery")
    # one big chandelier through both floors
    grand_chandelier(0, F2 + 8, ZF - 11)
    for x in (-7, 7):
        for y in (F1, F2, F3):
            chandelier(x, y + 8, ZF - 4, 2, 0)
    for y in (F1, F2):
        for x in (-6, 6, -9, 9):
            if (abs(x), y) != (9, F2):
                chandelier(x, y + 8, ZF - 20, 1, 0)
        for x in (-5, 5):
            chandelier(x, y + 8, ZF - 11, 2, 0)
    # the dais: throne, crest, drapes
    solid(-5, F1, ZF - 21, 5, F1, ZF - 19, "polished_deepslate")
    for x in range(-5, 6):
        item(x, F1, ZF - 18, "polished_deepslate_stairs[facing=north]", "dais")
    for x in range(-1, 2):
        for z in range(ZF - 17, ZF - 1):
            item(x, F1, z, "red_carpet", "hall")
        for z in (ZF - 19, ZF - 20):
            item(x, F1 + 1, z, "red_carpet", "dais")
    solid(-4, F1 + 1, zb, 4, F1 + 8, zb, "smooth_quartz")
    crest(0, F1 + 8, zb)
    item(0, F1 + 1, ZF - 21, "red_nether_brick_stairs[facing=north]", "throne")
    for x in (-1, 1):
        item(x, F1 + 1, ZF - 21, "gold_block", "throne")
        item(x, F1 + 2, ZF - 21, "lantern", "throne")
    for x in (-5, 5):
        solid(x, F1 + 1, zb, x, F1 + 8, zb, "gold_block")
        item(x, F1 + 1, ZF - 21, "potted_blue_orchid", "dais")
    for x in (-3, 3):
        item(x, F1 + 1, ZF - 21, "polished_blackstone", "dais")
        item(x, F1 + 2, ZF - 21, "candle[candles=4,lit=true]", "dais")
    for s in (-1, 1):                                                            # quiet corners behind the stairs
        solid(s * 8, F1 + 2, zb, s * 10, F1 + 6, zb, "light_blue_wool")
        solid(s * 9, F1 + 3, zb, s * 9, F1 + 5, zb, "gold_block")
        solid(s * 8, F1 + 7, zb, s * 10, F1 + 7, zb, "stripped_dark_oak_log[axis=x]")
        for z in (ZF - 19, ZF - 20):
            item(s * 10, F1, z, f"dark_oak_stairs[facing={'east' if s > 0 else 'west'}]", "corner")
        item(s * 10, F1, ZF - 21, "potted_spruce_sapling", "corner")
        for x in (3, 9):
            item(s * x, F1, ZF - 2, "potted_spruce_sapling", "hall")
        for x in (5, 6, 7):                                                     # waiting benches by the entrance
            item(s * x, F1, ZF - 2, "dark_oak_stairs[facing=south]", "hall")
    b.npc("mayor", 0, F1 + 1, ZF - 20, "<#FFD54F><b>THE MAYOR</b>", ("player_command", "mayor"))
    for x in (-3, 3):
        b.npc(f"capitol_guard_{'west' if x < 0 else 'east'}", x, F1, ZF - 4, "<#4FC3F7>Capitol Guard", *b.chatter(
            "<#4FC3F7>Laws to the left, gold to the right, mayor straight ahead.", "<#4FC3F7>No weapons in the hall. <gray>Snowballs are a grey area.",
            "<#4FC3F7>The mayor's in a meeting. <gray>The mayor is always in a meeting." if x < 0 else "<#4FC3F7>There is no secret archive. <gray>Please stop asking."),
            skin="capitol_guard_v2.png")
    for s, side in ((-1, "west"), (1, "east")):                                   # which way to go, at the foot of each staircase
        text(f"directory_{side}", s * 7 + .5, F1 + 3.1, ZF - 6.5, 0, title(
            "UPSTAIRS", "<#BFE9FF>1st <white>Library, Mayors, Ballroom", "<#BFE9FF>2nd <white>Mayor's office, Lounge"),
            scale=.8, billboard="vertical", view=14)


def grand_chandelier(x, y, z):
    item(x, y, z, "iron_chain[axis=y]", "chandelier")
    y -= 1
    for tier, (r, dy) in enumerate(((1, 0), (2, -3))):
        q = y + dy
        for k in range(1, 3 if tier == 0 else 1):
            item(x, q - k, z, "iron_chain[axis=y]", "chandelier")
        item(x, q, z, "gold_block", "chandelier")
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for k in range(1, r + 1):
                item(x + dx * k, q, z + dz * k, "dark_oak_fence", "chandelier")
            item(x + dx * r, q - 1, z + dz * r, "lantern[hanging=true]", "chandelier")
            item(x + dx * r, q + 1, z + dz * r, "white_candle[candles=1,lit=true]", "chandelier")
    item(x, y - 4, z, "sea_lantern", "chandelier")
    item(x, y - 5, z, "lantern[hanging=true]", "chandelier")


def crest(cx, top, z):
    """The crowned V, 9 wide and 6 high, set into a wall that faces south."""
    for i, row in enumerate(CREST):
        for k, c in enumerate(row):
            if c != ".":
                b.put(cx - 4 + k, top - i, z, CREST_BLOCKS[c])


def gallery():
    """First floor of the hall: the Hall of Mayors around the opening."""
    zb = ZF - 22
    for x in range(-10, 11):                                                    # parquet with a dark edge
        for z in range(zb + 1, ZF - 1):
            if b.get(x, F2 - 1, z) == "dark_oak_planks":
                b.put(x, F2 - 1, z, "dark_oak_planks" if abs(x) in (4, 7, 10) or z in (zb + 1, ZF - 2) else "spruce_planks")
    solid(-6, F2 + 1, zb, 6, F2 + 7, zb, "blue_wool")                              # the wall of mayors
    for x in (-7, -3, 3, 7):
        solid(x, F2, zb, x, F2 + 8, zb, "gold_block" if abs(x) == 3 else "quartz_pillar[axis=y]")
    solid(-2, F2 + 1, zb, 2, F2 + 7, zb, "polished_blackstone")
    for x, head in ((-5, "iron_block"), (5, "copper_block")):                      # two busts, with room for real mayors later
        item(x, F2, zb + 1, "chiseled_quartz_block", "busts")
        item(x, F2 + 1, zb + 1, "smooth_quartz_slab[type=bottom]", "busts")
        solid(x - 1, F2 + 2, zb, x + 1, F2 + 5, zb, "stripped_dark_oak_log[axis=y]")
        solid(x, F2 + 3, zb, x, F2 + 4, zb, head)
    text("mayors", .5, F2 + 3.2, zb + 1.04, 0, title("HALL OF MAYORS", "In office now", "<#FFD54F><b>%vetocore_mayor%</b>",
                                                    "<#BFE9FF>%vetocore_election_when%"), scale=1.5, width=170, view=28, refresh=60, plate=False)
    for x in (-5, 5):
        text(f"frame_{'west' if x < 0 else 'east'}", x + .5, F2 + 5.15, zb + 1.04, 0, ["<#FFD54F>Next mayor", "<white>Could be you"], scale=.8, view=14, plate=False)
    for x in range(-2, 3):
        for z in (ZF - 18, ZF - 19):
            item(x, F2, z, "blue_carpet", "gallery")
    for x in range(-6, 7):
        for z in (ZF - 3, ZF - 4):
            item(x, F2, z, "blue_carpet", "gallery")
    for x in (-3, -2, 2, 3):                                                      # benches under the front window
        item(x, F2, ZF - 2, "dark_oak_stairs[facing=south]", "gallery")
    for x in (-5, 5):
        item(x, F2, ZF - 2, "potted_blue_orchid", "gallery")
    for s in (-1, 1):
        item(s * 10, F2, ZF - 21, "potted_spruce_sapling", "gallery")


def council():
    r = Room("council", -1, F1)
    r.shell("polished_diorite", "polished_blackstone", "quartz_bricks")
    r.curtains("blue")
    r.rug(4, 5, 12, 14, "blue", "light_blue")
    for a in range(6, 11):                                                      # the table stands on the rug
        for d in range(7, 13):
            b.put(*r.xyz(a, 0, d), "air")
            if a in (6, 10) or d in (7, 12):
                r.put(a, 0, d, "dark_oak_planks" if a in (6, 10) and d in (7, 12) else "dark_oak_slab[type=top]")
            else:
                r.put(a, 0, d, "dark_oak_slab[type=top]")
    for d in (7, 9, 11):
        for a, f in ((5, "{in}"), (11, "{out}")):
            b.put(*r.xyz(a, 0, d), "air")
            r.put(a, 0, d, f"dark_oak_stairs[facing={f}]")
    b.put(*r.xyz(8, 0, 13), "air")
    r.put(8, 0, 13, "red_nether_brick_stairs[facing=north]")                       # the mayor's chair, at the head
    r.put(8, 1, 10, "candle[candles=4,lit=true]")
    for a, d in ((6, 9), (10, 9), (6, 11), (10, 11), (6, 7), (10, 7), (8, 12)):
        r.put(a, 1, d, "white_carpet")                                            # papers
    r.put(8, 1, 7, "potted_blue_orchid")
    # the speaker's stand in the outer wall
    r.build(16, 0, 7, 18, 6, 13, "air")
    r.build(16, 7, 7, 18, 7, 13, "stripped_dark_oak_log[axis=z]")
    r.build(16, -1, 7, 18, -1, 13, "polished_blackstone")
    r.build(17, 0, 7, 18, 0, 13, "dark_oak_planks")
    for d in range(8, 13):
        r.put(16, 0, d, "dark_oak_stairs[facing={out}]")
    for d in (7, 13):
        r.row(16, 0, d, 16, 6, d, "blue_wool")
    r.build(19, 1, 8, 19, 6, 12, "blue_wool")
    r.build(19, 2, 10, 19, 5, 10, "gold_block")
    r.put(17, 1, 10, "lectern[facing={in}]")
    for d in (7, 13):
        r.put(18, 1, d, "sea_lantern")
    # three voting booths along the back wall
    for a in (2, 6, 10, 14):
        r.row(a, 0, 18, a, 2, 19, "light_blue_wool")
    for a in range(2, 15):
        r.put(a, 3, 18, "dark_oak_slab[type=bottom]")
        r.put(a, 3, 19, "dark_oak_slab[type=bottom]")
    for i, a in enumerate((4, 8, 12)):
        r.put(a, 0, 19, "lectern[facing=south]")
        r.put(a - 1, 0, 19, "candle[candles=3,lit=true]")
        x, y, z = r.xyz(a, 0, 19)
        b.show(f"booth_click_{i + 1}", "click", x + .5, y, z + .5, size=(1.3, 1.5), command="mayor")
    r.plaque("council", 8, 4.1, 19.4, title("VOTING BOOTHS", "Click a lectern to vote", "<#BFE9FF>%vetocore_election_when%"), scale=1.25, refresh=60)
    r.lamp(8, 10, 2, 2)
    r.lamp(8, 3, 2)
    r.lamp(8, 17, 2)
    door_sign("council", -1, F1, "COUNCIL CHAMBER", "Vote for the mayor")


def treasury():
    r = Room("treasury", 1, F1)
    r.shell("polished_deepslate", "polished_blackstone", "stone_bricks", base="polished_deepslate", rail="stripped_dark_oak_log",
            pilaster="polished_blackstone", cornice="polished_deepslate", ceiling="deepslate_tiles", beam="stripped_dark_oak_log")
    r.curtains("yellow")
    # front half: the bank counter
    for a in (6, 7, 8, 9, 10):
        r.put(a, 0, 7, "dark_oak_planks")
        if a != 8:
            r.put(a, 1, 7, "iron_bars")
    r.put(8, 1, 7, "bell[attachment=floor,facing=north]")
    r.rug(6, 3, 10, 5, "red", "yellow")
    for d in (7, 9):
        r.put(15, 0, d, "barrel[facing={in}]")
        r.put(15, 1, d, "barrel[facing={in}]")
    r.put(15, 0, 8, "barrel[facing=up]")
    r.put(15, 1, 8, "lantern")
    for d in (7, 8, 9):
        r.put(1, 0, d, "dark_oak_stairs[facing={in}]")
    # the vault: a bar wall with a round steel door standing open
    for a in range(1, 16):
        for h in range(0, 8):
            ring = max(abs(a - 8), abs(h - 1.5)) if h < 5 else 9
            if abs(a - 8) <= 1 and h <= 2:
                continue
            steel = abs(a - 8) <= 2 and h <= 3 and ring >= 1.5
            r.put(a, h, 11, "iron_block" if steel else "iron_bars")
    for h in range(0, 3):                                                       # the door leaf, swung inwards
        for d in (12, 13, 14):
            r.put(10, h, d, "iron_block" if (h, d) != (1, 13) else "gold_block")
    piles = {2: 3, 3: 2, 4: 1, 5: 2, 6: 3, 7: 4, 8: 5, 9: 4, 10: 3, 11: 2, 12: 1, 13: 2, 14: 3}
    for a, n in piles.items():                                                  # gold along the back, highest in the middle
        for h in range(n):
            r.put(a, h, 19, "gold_block" if (a + h) % 3 else "raw_gold_block")
        if n > 1 and a != 8:
            r.put(a, 0, 18, "raw_gold_block" if a % 2 else "gold_block")
    for a in (1, 15):
        r.put(a, 0, 19, "polished_blackstone")
        r.put(a, 1, 19, "lantern")
    for d in (13, 16, 17):
        r.put(1, 0, d, "barrel[facing={out}]")
        r.put(1, 1, d, "barrel[facing={out}]")
    r.put(1, 2, 16, "lantern")
    # behind the gold: a gap in the wall, a present, and the ladder down to the archive
    r.build(16, 0, 17, 17, 1, 17, "air")
    r.build(17, 0, 14, 17, 1, 20, "air")
    r.build(18, 0, 14, 18, 1, 14, "air")
    r.build(19, 1, 17, 19, 1, 17, "shroomlight")
    b.present(29, F1, ZF - 22, "yellow")
    r.plaque("treasury", 8, 5.1, 10.45, title("THE TREASURY", "Your taxes at work", "<gray>Look, don't touch"), scale=1.25)
    x, y, z = r.xyz(8, 0, 19)
    b.show("treasury_ingot", "item", x + .5, y + 5.5, z + .5, item="gold_ingot", scale=1.2, spin=9, bob=.12, view_exact=32)
    r.lamp(8, 7, 2, 1)
    r.lamp(8, 2, 1)
    r.lamp(8, 14, 2, 1)
    r.lamp(3, 17, 2)
    r.lamp(13, 17, 2)
    door_sign("treasury", 1, F1, "THE TREASURY", "Where your taxes sleep")


def archive():
    """Under the treasury: down the ladder behind the gold."""
    solid(23, -9, ZF - 23, 31, -3, ZF - 13, "deepslate_bricks")
    solid(24, -8, ZF - 22, 30, -4, ZF - 14, "air")
    solid(24, -9, ZF - 22, 30, -9, ZF - 14, "deepslate_tiles")
    for x in (24, 30):
        for z in (ZF - 14, ZF - 22):
            solid(x, -8, z, x, -4, z, "dark_oak_log[axis=y]")
    for y in range(-8, F1):
        b.put(30, y, ZF - 16, "ladder[facing=west]")
    b.put(31, -6, ZF - 16, "shroomlight")
    for z in (ZF - 21, ZF - 19):                                                 # rows of files
        for x in range(24, 28):
            for h in range(3):
                item(x, -8 + h, z, "chiseled_bookshelf[facing=south]" if (x + h) % 3 else "bookshelf", "archive")
    item(24, -8, ZF - 16, "dark_oak_planks", "archive")
    item(24, -8, ZF - 15, "barrel[facing=up]", "archive")
    item(24, -7, ZF - 16, "candle[candles=4,lit=true]", "archive")
    item(25, -8, ZF - 16, "dark_oak_stairs[facing=east]", "archive")
    for x in (26, 27, 28):
        for z in (ZF - 16, ZF - 15):
            item(x, -8, z, "purple_carpet", "archive")
    chandelier(27, -4, ZF - 17, 1, 0, "archive", "soul_lantern")
    item(24, -4, ZF - 18, "shroomlight", "archive")
    item(30, -4, ZF - 20, "shroomlight", "archive")
    b.present(26, -8, ZF - 14, "purple")
    b.PLACES.append(("archive", 28, -8, ZF - 16))
    b.holo("egg_vault", 27.5, -5, ZF - 16.5, ["<#FFD54F>The Mayor's secret archive", "<gray>Every veto ever cast is filed here.", "<gray>You were never here."], 6)


def library():
    r = Room("library", -1, F2)
    r.shell("dark_oak_planks", "spruce_planks", "bookshelf", base="dark_oak_planks", pilaster=None, cornice="dark_oak", windows=6)
    for d in range(6, 20):                                                       # shelves from the floor up, in bays
        for a in (0, 16):
            r.build(a, 0, d, a, 7, d, "dark_oak_log[axis=y]" if d % 4 == 3 else "bookshelf")
    for a in range(1, 16):
        r.build(a, 0, 20, a, 7, 20, "dark_oak_log[axis=y]" if a % 4 == 0 else "bookshelf")
    r.build(1, 0, 0, 15, 7, 0, "stripped_dark_oak_log[axis=y]")
    for a in (3, 11):
        r.build(a, 2, 0, a + 2, 6, 0, "air")
    r.curtains("green", 6)
    # the upper gallery: along both sides and the back, stairs on the hall side
    for a in range(1, 16):
        for d in range(7, 20):
            if a >= 13 or d >= 17 or (a <= 3 and d >= 11):
                r.put(a, 4, d, "spruce_planks")
    for i in range(5):
        for a in (1, 2):
            r.put(a, i, 6 + i, "dark_oak_stairs[facing=north]")
            for h in range(i):
                r.put(a, h, 6 + i, "dark_oak_planks")
    for a, d in ((3, 11), (3, 17), (13, 7), (13, 12), (13, 17), (8, 17)):            # posts
        r.row(a, 0, d, a, 3, d, "stripped_dark_oak_log[axis=y]")
    for d in range(11, 18):
        r.put(3, 5, d, "dark_oak_fence")
    for d in range(7, 18):
        r.put(13, 5, d, "dark_oak_fence")
    for a in range(4, 13):
        r.put(a, 5, 17, "dark_oak_fence")
    for a in (14, 15):
        r.put(a, 5, 7, "dark_oak_fence")
    for i in range(4):                                                           # solid banister up the open side of the stairs
        r.put(3, i, 7 + i, "dark_oak_stairs[facing=north]")
        for h in range(i):
            r.put(3, h, 7 + i, "dark_oak_planks")
    # reading room
    r.rug(5, 5, 11, 14, "green", "brown")
    for d in (8, 12):
        for a in (7, 8, 9):
            b.put(*r.xyz(a, 0, d), "air")
            r.put(a, 0, d, "dark_oak_planks" if a != 8 else "dark_oak_slab[type=top]")
            for e, f in ((d - 1, "south"), (d + 1, "north")):
                if a != 8:
                    b.put(*r.xyz(a, 0, e), "air")
                    r.put(a, 0, e, f"dark_oak_stairs[facing={f}]")
        r.put(8, 1, d, "lantern")
        r.put(7, 1, d, "candle[candles=2,lit=true]")
    r.put(8, 0, 19, "lectern[facing=south]")
    r.put(5, 0, 19, "enchanting_table")
    r.put(11, 0, 19, "cartography_table")
    for a in (6, 10):
        r.put(a, 0, 19, "potted_fern")
    for d in (10, 14):
        r.put(15, 0, d, "red_nether_brick_stairs[facing={out}]")                     # reading chairs under the gallery
    r.put(15, 0, 12, "barrel[facing=up]")
    r.put(15, 1, 12, "lantern")
    for a, d in ((14, 9), (14, 16), (2, 14), (5, 18), (11, 18)):
        r.put(a, 3, d, "lantern[hanging=true]")
    for a, d in ((14, 13), (2, 18), (8, 18), (14, 18)):
        r.put(a, 5, d, "brown_carpet")
    # a gap in the shelves by the window
    r.build(16, 0, 2, 17, 1, 2, "air")
    r.build(17, 0, 1, 17, 1, 1, "air")
    r.build(18, 1, 2, 18, 1, 2, "shroomlight")
    r.lamp(8, 10, 1, 2)
    r.lamp(8, 3, 2)
    r.plaque("library", 8, 6.2, 19.45, title("THE BIG LIBRARY", "Every law, every veto", "<#BFE9FF>Guide: <white>/guide"), scale=1.25)
    door_sign("library", -1, F2, "THE BIG LIBRARY", "Shhh")


def ballroom():
    r = Room("ballroom", 1, F2)
    r.shell("polished_diorite", "dark_oak_planks", "white_terracotta", base="smooth_quartz", windows=6)
    for a in range(2, 15):
        for d in range(2, 16):
            r.build(a, -1, d, a, -1, d, "polished_blackstone" if (a + d) % 2 else "polished_diorite")
    r.curtains("red", 6)
    for d in (8, 12):                                                            # tall windows onto the ice, lit from behind
        r.build(16, 1, d - 1, 16, 6, d + 1, "light_blue_stained_glass")
        r.build(17, 1, d - 1, 17, 6, d + 1, "packed_ice")
        r.build(17, 2, d, 17, 5, d, "sea_lantern")
        r.build(16, 7, d - 1, 16, 7, d + 1, "gold_block")
        for q in (d - 1, d + 1):
            r.put(15, 0, q, "red_nether_brick_stairs[facing={out}]")
        r.put(15, 0, d, "potted_blue_orchid")
    for d in (8, 9, 11, 12):
        r.put(1, 0, d, "red_nether_brick_stairs[facing={in}]")
    r.put(1, 0, 10, "dark_oak_planks")
    r.put(1, 1, 10, "candle[candles=4,lit=true]")
    # the stage
    for a in range(1, 16):
        for d in range(16, 20):
            r.put(a, 0, d, "dark_oak_planks")
    for a in range(6, 11):
        b.put(*r.xyz(a, 0, 16), "air")
        r.put(a, 0, 16, "dark_oak_stairs[facing=north]")
    for a in (1, 2, 14, 15):
        r.row(a, 1, 18, a, 7, 18, "red_wool")
    r.row(3, 7, 18, 13, 7, 18, "red_wool")
    for a in range(3, 14, 2):
        r.put(a, 6, 18, "yellow_wool")
    r.row(4, 1, 19, 12, 5, 19, "black_wool")
    for a, h in ((4, 5), (12, 5), (5, 3), (11, 3)):                   # stars on the backdrop
        r.build(a, h, 19, a, h, 19, "sea_lantern")
    # grand piano: keys, body, lid, stool
    r.put(5, 1, 17, "polished_blackstone_stairs[facing={out},half=top]")
    for a in (6, 7):
        r.put(a, 1, 17, "polished_blackstone")
        r.put(a, 1, 18, "polished_blackstone")
    r.put(5, 1, 18, "polished_blackstone_stairs[facing={out},half=top]")
    r.put(5, 2, 17, "white_carpet")
    r.put(5, 2, 18, "white_carpet")
    r.put(7, 2, 18, "candle[candles=3,lit=true]")
    r.put(4, 1, 17, "dark_oak_stairs[facing={in}]")
    r.put(10, 1, 18, "note_block")
    r.put(11, 1, 18, "jukebox")
    r.put(12, 1, 18, "note_block")
    # snacks between the windows
    for a in (7, 8, 9):
        r.put(a, 0, 1, "dark_oak_planks")
    r.put(7, 1, 1, "cake")
    r.put(8, 1, 1, "candle[candles=4,lit=true]")
    r.put(9, 1, 1, "cake")
    r.lamp(8, 10, 2, 2)
    r.lamp(4, 7, 2)
    r.lamp(12, 7, 2)
    r.lamp(4, 13, 2)
    r.lamp(12, 13, 2)
    r.plaque("ballroom", 8, 3.6, 18.4, title("THE BALLROOM", "Best dancer gets nothing"), scale=1.1)
    door_sign("ballroom", 1, F2, "THE BALLROOM", "Dress code: anything but dirt")


def office():
    """Top of the hall. The stairs come up behind the back screen, the desk looks at the balcony."""
    zb = ZF - 22
    for x in (-7, 7):
        solid(x, F3, ZF - 19, x, F3 + 8, ZF - 8, "quartz_bricks")
        solid(x, F3, ZF - 19, x, F3 + 1, ZF - 8, "dark_oak_planks")
        solid(x, F3 + 2, ZF - 19, x, F3 + 2, ZF - 8, "stripped_dark_oak_log[axis=z]")
        solid(x, F3, ZF - 8, x, F3 + 8, ZF - 8, "quartz_pillar[axis=y]")
    solid(-6, F3, ZF - 19, 6, F3 + 8, ZF - 19, "quartz_bricks")
    solid(-6, F3, ZF - 19, 6, F3 + 1, ZF - 19, "dark_oak_planks")
    for s in (-1, 1):
        solid(s * 5, F3, ZF - 19, s * 6, F3 + 3, ZF - 19, "air")
        solid(s * 5, F3 + 4, ZF - 19, s * 6, F3 + 4, ZF - 19, "stripped_dark_oak_log[axis=x]")
        solid(s * 4, F3, ZF - 19, s * 4, F3 + 8, ZF - 19, "gold_block")
    solid(-3, F3 + 2, ZF - 19, 3, F3 + 8, ZF - 19, "blue_wool")
    for x, h in ((-3, 7), (-3, 6), (-2, 5), (-1, 4), (0, 3), (1, 4), (2, 5), (3, 6), (3, 7), (-1, 7), (0, 7), (1, 7), (-1, 8), (1, 8)):
        b.put(x, F3 + h, ZF - 19, "gold_block" if h > 6 and abs(x) < 2 else "light_blue_concrete")
    for x in range(-10, 11):
        for z in range(zb + 1, ZF - 1):
            if b.get(x, F3 - 1, z) == "dark_oak_planks" and (abs(x) + abs(z)) % 4 == 0:
                b.put(x, F3 - 1, z, "spruce_planks")
    for x in range(-4, 5):                                                       # rug, with the desk standing on bare floor
        for z in range(ZF - 13, ZF - 5):
            item(x, F3, z, ("light_blue" if abs(x) == 4 or z in (ZF - 13, ZF - 6) else "blue") + "_carpet", "office")
    for x in range(-3, 4):                                                       # the desk: a U around the chair
        item(x, F3, ZF - 15, "dark_oak_planks", "desk")
    for x in (-3, 3):
        item(x, F3, ZF - 16, "dark_oak_planks", "desk")
    item(0, F3, ZF - 17, "red_nether_brick_stairs[facing=north]", "desk")
    item(0, F3 + 1, ZF - 15, "bell[attachment=floor,facing=north]", "desk")
    item(-2, F3 + 1, ZF - 15, "candle[candles=3,lit=true]", "desk")
    item(2, F3 + 1, ZF - 15, "white_carpet", "desk")
    item(3, F3 + 1, ZF - 16, "potted_blue_orchid", "desk")
    item(-3, F3 + 1, ZF - 16, "lantern", "desk")
    for x in (-2, 2):                                                            # visitors
        b.put(x, F3, ZF - 12, "air")
        item(x, F3, ZF - 12, "dark_oak_stairs[facing=south]", "office")
    for s in (-1, 1):
        for z in range(ZF - 17, ZF - 10):                                         # bookcases along both sides
            edge = z in (ZF - 17, ZF - 11)
            for h in range(4):
                item(s * 6, F3 + h, z, "dark_oak_log[axis=y]" if edge else "bookshelf", "office")
            item(s * 6, F3 + 4, z, "dark_oak_slab[type=bottom]", "office")
        item(s * 6, F3, ZF - 9, "barrel[facing=up]", "office")
        item(s * 6, F3 + 1, ZF - 9, "lantern", "office")
        for x in (4, 5):
            item(s * x, F3, ZF - 2, "dark_oak_stairs[facing=south]", "office")
        item(s * 3, F3, ZF - 2, "potted_spruce_sapling", "office")
        item(s * 9, F3, ZF - 2, "potted_blue_orchid", "office")
        chandelier(s * 9, F3 + 8, ZF - 20, 2, 0, "office")
    chandelier(0, F3 + 8, ZF - 11, 2, 2, "office")
    chandelier(0, F3 + 8, ZF - 20, 2, 0, "office")
    solid(-3, F3 + 1, zb, 3, F3 + 6, zb, "stripped_dark_oak_log[axis=x]")              # welcome board at the top of the stairs
    solid(-2, F3 + 2, zb, 2, F3 + 5, zb, "polished_blackstone")
    text("top_floor", .5, F3 + 2.7, zb + 1.04, 0, title("THE MAYOR'S FLOOR", "Knock first"), scale=1.05, width=170, view=16, plate=False)
    text("office", .5, F3 + .16, ZF - 13.96, 0, ["<#FFD54F><b>THE MAYOR'S DESK</b>", "<white><b>%vetocore_mayor%</b> <#BFE9FF>Vetoes left: %vetocore_vetoes_left%"],
         scale=1.1, view=20, refresh=60, plate=False)                                     # a name plate on the front of the desk


def bedroom():
    r = Room("bedroom", -1, F3)
    r.shell("spruce_planks", "dark_oak_planks", "calcite")
    r.curtains("light_blue")
    # four-poster bed
    for a in (6, 10):
        for d in (16, 19):
            r.row(a, 0, d, a, 3, d, "stripped_dark_oak_log[axis=y]")
    for a in range(6, 11):
        for d in range(16, 20):
            r.put(a, 4, d, "light_blue_wool" if a in (6, 10) or d in (16, 19) else "white_wool")
    for a in (7, 8, 9):
        r.put(a, 0, 19, "light_blue_bed[facing=north,part=head]")
        r.put(a, 0, 18, "light_blue_bed[facing=north,part=foot]")
        r.put(a, 0, 17, "dark_oak_slab[type=bottom]")
        r.build(a, 1, 20, a, 3, 20, "blue_wool")
    for a in (5, 11):
        r.put(a, 0, 19, "barrel[facing=up]")
        r.put(a, 1, 19, "lantern")
    r.rug(4, 9, 12, 15, "white", "light_blue")
    # wardrobe in the back corner, by the hall wall
    for d in (17, 18, 19):
        r.row(1, 0, d, 1, 2, d, "dark_oak_planks")
        r.put(1, 3, d, "dark_oak_slab[type=bottom]")
    r.row(15, 0, 17, 15, 2, 19, "bookshelf")
    for d in (17, 18, 19):
        r.put(15, 3, d, "dark_oak_slab[type=bottom]")
    # the bath, set into the outer wall
    r.build(16, 0, 7, 18, 5, 13, "air")
    r.build(16, -1, 7, 19, -1, 13, "prismarine_bricks")
    r.build(19, 0, 7, 19, 5, 13, "prismarine_bricks")
    r.build(16, 0, 6, 18, 5, 6, "prismarine_bricks")
    r.build(16, 0, 14, 18, 5, 14, "prismarine_bricks")
    for d in range(7, 14):
        for a in (16, 17, 18):
            edge = a == 16 or d in (7, 13)
            r.put(a, 0, d, "smooth_quartz" if edge else "water")
    for d in (7, 13):
        r.put(18, 1, d, "candle[candles=4,lit=true]")
        r.put(16, 1, d, "potted_fern")
    r.build(19, 3, 10, 19, 4, 10, "sea_lantern")
    r.put(15, 0, 10, "smooth_quartz_stairs[facing={out}]")
    # sofa corner and writing desk
    for d in (8, 9, 10, 11):
        r.put(1, 0, d, "dark_oak_stairs[facing={in}]")
    r.put(1, 0, 12, "barrel[facing=up]")
    r.put(1, 1, 12, "potted_blue_orchid")
    for a in (7, 8, 9):
        r.put(a, 0, 2, "dark_oak_planks" if a != 8 else "dark_oak_slab[type=top]")
    r.put(8, 0, 3, "dark_oak_stairs[facing=north]")
    r.put(7, 1, 2, "candle[candles=3,lit=true]")
    r.put(9, 1, 2, "potted_fern")
    r.lamp(8, 11, 2, 2)
    r.lamp(8, 3, 2)
    r.lamp(3, 17, 2)
    r.lamp(13, 17, 2)
    r.plaque("bedroom", 8, 5.3, 15.45, title("THE MAYOR'S BED", "Laws are made here", "<gray>Mostly at 3 AM"), scale=.9, view=14)
    door_sign("bedroom", -1, F3, "MAYOR'S BEDROOM", "Do not disturb")


def lounge():
    r = Room("lounge", 1, F3)
    r.shell("dark_oak_planks", "spruce_planks", "quartz_bricks")
    r.curtains("red")
    # fireplace in the outer wall
    r.build(16, 0, 7, 16, 8, 13, "bricks")
    r.build(16, 0, 9, 17, 2, 11, "air")
    r.build(17, -1, 9, 17, -1, 11, "bricks")
    r.build(18, 0, 8, 18, 3, 12, "bricks")
    r.build(17, 3, 8, 17, 3, 12, "bricks")
    for d in (8, 12):
        r.build(17, 0, d, 17, 2, d, "bricks")
        r.put(15, 0, d, "polished_blackstone")
        r.put(15, 1, d, "lantern")
    for d in range(7, 14):
        r.put(15, 3, d, "stripped_dark_oak_log[axis=z]")                            # mantelpiece
    for d, thing in ((7, "potted_fern"), (9, "candle[candles=3,lit=true]"), (11, "candle[candles=3,lit=true]"), (13, "potted_fern")):
        r.put(15, 4, d, thing)
    for d in (9, 10, 11):
        r.put(17, 0, d, "campfire[lit=true,facing=north]")
    # sofas round the fire
    r.rug(8, 7, 13, 13, "red", "orange")
    for d in (8, 9, 10, 11, 12):
        b.put(*r.xyz(8, 0, d), "air")
        r.put(8, 0, d, "red_nether_brick_stairs[facing={in}]")
    for a in (10, 11, 12):
        for d, f in ((7, "south"), (13, "north")):
            b.put(*r.xyz(a, 0, d), "air")
            r.put(a, 0, d, f"red_nether_brick_stairs[facing={f}]")
    for d in (9, 10, 11):
        b.put(*r.xyz(11, 0, d), "air")
        r.put(11, 0, d, "dark_oak_planks" if d != 10 else "dark_oak_slab[type=top]")
    r.put(11, 1, 9, "cake")
    r.put(11, 1, 11, "candle[candles=2,lit=true]")
    # the bar along the back wall
    for a in (3, 4, 5, 6, 7, 8, 9, 10):
        r.put(a, 0, 17, "dark_oak_planks")
    for a in (4, 6, 8):
        r.put(a, 0, 16, "dark_oak_stairs[facing=south]")
    for a, thing in ((3, "lantern"), (5, "candle[candles=2,lit=true]"), (7, "cake"), (10, "lantern")):
        r.put(a, 1, 17, thing)
    for a in range(3, 11):
        r.build(a, 1, 20, a, 5, 20, "barrel[facing=south]" if a % 2 else "stripped_dark_oak_log[axis=y]")
    for a in range(3, 11):
        r.put(a, 3, 19, "dark_oak_slab[type=top]")
        if a % 2 == 0:
            r.put(a, 4, 19, "candle[candles=1,lit=true]" if a % 4 else "potted_fern")
    # the pool table
    for a in (3, 4, 5):
        for d in (8, 9, 10, 11, 12):
            r.put(a, 0, d, "dark_oak_planks" if d in (8, 12) else "green_wool")
    # chess by the window
    for a, block in ((7, "dark_oak_stairs[facing={in}]"), (8, "dark_oak_fence"), (9, "dark_oak_stairs[facing={out}]")):
        r.put(a, 0, 2, block)
    r.put(8, 1, 2, "dark_oak_pressure_plate")
    # a gap behind the bar
    r.build(16, 0, 19, 18, 1, 19, "air")
    r.build(18, 0, 18, 18, 1, 18, "shroomlight")
    r.lamp(8, 10, 2, 2)
    r.lamp(4, 10, 3)
    r.lamp(8, 3, 2)
    r.lamp(3, 17, 1)
    r.lamp(13, 17, 2)
    r.plaque("lounge", 14.45, 5.6, 10, title("THE LOUNGE", "Deals get made here"), yaw=EAST_WALL, scale=1.0, view=18)
    door_sign("lounge", 1, F3, "THE LOUNGE", "Members of the public welcome")


# --- the front ------------------------------------------------------------------------------------------------------
def column(x, z, y, h, r=1.6):
    for y0, y1, rr, block in ((y, y, r + .9, "smooth_quartz"), (y + 1, y + h - 2, r, "quartz_pillar[axis=y]"), (y + h - 1, y + h - 1, r + .9, "smooth_quartz")):
        b.shape(lambda p, _, q: (p - x) ** 2 + (q - z) ** 2 <= rr * rr, x - 3, y0, z - 3, x + 3, y1, z + 3, block)


def front():
    w = ZF - 1                                                                   # the wall itself
    # wall: dark base, bands at each floor, pilasters behind the columns
    solid(-33, 0, w, 33, 3, w, "polished_diorite")
    for y in (12, 13, 23, 34, 35, 40):
        solid(-33, y, w, 33, y, w, "smooth_quartz")
    for x in (-32, -28, -20, -12, 12, 20, 28, 32):
        solid(x, 4, w, x, 39, w, "quartz_pillar[axis=y]")
    solid(-33, 41, ZF - 24, 33, 41, w, "smooth_quartz")
    # steps, two rows of columns, balcony, pediment
    solid(-30, 0, ZF, 30, 2, ZF + 7, "polished_diorite")
    for x in range(-30, 31):
        b.put(x, 2, ZF + 7, "smooth_quartz")
    for i in range(3):
        solid(-10, i, ZF + 10 - i, 10, i, ZF + 10 - i, "smooth_quartz_stairs[facing=north]")
        solid(-10, 0, ZF + 9 - i, 10, i, ZF + 8, "polished_diorite")
    for s in (-1, 1):                                                              # solid cheeks beside the steps, a light on each
        solid(s * 11, 0, ZF + 8, s * 12, 2, ZF + 10, "smooth_quartz")
        solid(s * 11, 3, ZF + 9, s * 12, 3, ZF + 10, "polished_blackstone")
        for x in (11, 12):
            b.put(s * x, 4, ZF + 9, "lantern")
    for x in (-28, -20, -12, -5, 5, 12, 20, 28):
        column(x, ZF + 4, 3, 19)
    solid(-31, 22, ZF, 31, 24, ZF + 7, "smooth_quartz")
    solid(-31, 24, ZF + 7, 31, 24, ZF + 7, "gold_block")
    for x in range(-31, 32):
        b.put(x, 25, ZF + 7, "polished_diorite" if x % 4 == 0 or abs(x) == 31 else "diorite_wall[east=low,west=low,up=true]")
    for z in range(ZF, ZF + 7):
        for x in (-31, 31):
            b.put(x, 25, z, "polished_diorite" if z % 4 == 0 else "diorite_wall[north=low,south=low,up=true]")
    for x in (-20, -12, -5, 5, 12, 20):
        column(x, ZF + 4, 25, 15)
    solid(-23, 40, ZF, 23, 41, ZF + 7, "smooth_quartz")
    solid(-23, 41, ZF + 7, 23, 41, ZF + 7, "gold_block")
    for i in range(12):
        solid(-23 + 2 * i, 42 + i, ZF, 23 - 2 * i, 42 + i, ZF + 5, "smooth_quartz")
        for s in (-1, 1):                                                          # half steps, so the roof line runs smoothly
            solid(s * (23 - 2 * i), 42 + i, ZF, s * (23 - 2 * i), 42 + i, ZF + 5, "smooth_quartz_slab[type=bottom]")
        if 0 < i < 10:
            solid(-19 + 2 * i, 42 + i, ZF + 5, 19 - 2 * i, 42 + i, ZF + 5, "quartz_bricks")
    b.shape(lambda a, q, _: (a * a + (q - 46) ** 2) < 3.2 ** 2, -4, 42, ZF + 6, 4, 50, ZF + 6, "gold_block")
    # windows with sills and heads
    for lo, hi, xs in ((5, 10, (-24, -16, 16, 24)), (16, 20, (-24, -16, -8, 0, 8, 16, 24)), (27, 32, (-16, -8, 8, 16, -24, 24))):
        for x in xs:
            solid(x - 1, lo, w, x + 1, hi, w, "yellow_stained_glass")
            for q in (-2, 2):
                solid(x + q, lo - 1, w, x + q, hi + 1, w, "stripped_dark_oak_log[axis=y]")
            solid(x - 1, lo - 1, w, x + 1, lo - 1, w, "stripped_dark_oak_log[axis=x]")
            solid(x - 1, hi + 1, w, x + 1, hi + 1, w, "stripped_dark_oak_log[axis=x]")
            for q in range(-2, 3):
                if b.get(x + q, hi + 2, ZF) == "air":
                    b.put(x + q, hi + 2, ZF, "smooth_quartz_slab[type=bottom]")
                if b.get(x + q, lo - 2, ZF) == "air":
                    b.put(x + q, lo - 2, ZF, "smooth_quartz_slab[type=top]")
    # the entrance
    solid(-4, 3, w, 4, 11, w, "gold_block")
    solid(-2, 3, ZF - 2, 2, 9, w, "air")
    for x in (-3, 3):
        solid(x, 3, w, x, 10, w, "stripped_dark_oak_log[axis=y]")
    solid(-3, 10, w, 3, 10, w, "stripped_dark_oak_log[axis=x]")
    solid(-2, F3, w, 2, F3 + 5, w, "air")                                            # balcony doors
    for x in (-3, 3):
        solid(x, F3, w, x, F3 + 6, w, "stripped_dark_oak_log[axis=y]")
    solid(-2, F3 + 6, w, 2, F3 + 6, w, "stripped_dark_oak_log[axis=x]")
    for x in range(-1, 2):
        for z in range(ZF, ZF + 8):
            item(x, F1, z, "red_carpet", "porch")
    for x in (-24, 24):                                                             # banners: a gold V, a pointed end
        solid(x - 2, 10, ZF + 7, x + 2, 21, ZF + 7, "light_blue_wool")
        solid(x - 2, 21, ZF + 7, x + 2, 21, ZF + 7, "gold_block")
        for q, y in ((-2, 18), (2, 18), (-2, 17), (2, 17), (-1, 16), (1, 16), (-1, 15), (1, 15), (0, 14)):
            b.put(x + q, y, ZF + 7, "gold_block")
        for q, y in ((-2, 10), (2, 10), (-2, 11), (2, 11), (-1, 10), (1, 10)):
            b.put(x + q, y, ZF + 7, "air")
    for x in (-16, -8, 0, 8, 16):                                                   # lamps between the columns
        for k in range(3):
            item(x, 21 - k, ZF + 4, "iron_chain[axis=y]", "porch")
        item(x, 18, ZF + 4, "lantern[hanging=true]", "porch")
    for x in (-24, -16, 16, 24):
        item(x, F1, ZF + 1, "spruce_leaves[persistent=true]", "porch")
        for q in (-1, 1):
            item(x + q, F1, ZF + 1, "spruce_leaves[persistent=true]", "porch")
    b.put(0, F3, ZF + 6, "lectern[facing=south]")
    for x in (-3, 3):
        b.put(x, F3, ZF + 6, "sea_lantern")
    b.show("capitol_name", "text", .5, 22.1, ZF + 8.03, scale=7.0, width=300, text=["<#0B2A4A><b>THE CAPITOL</b>"], shadow=False)
    b.show("clock_hour", "block", .5, 46.5, ZF + 7.12, block="polished_blackstone", hand="hour", hand_size=(.4, 1.7))
    b.show("clock_minute", "block", .5, 46.5, ZF + 7.2, block="light_blue_concrete", hand="minute", hand_size=(.25, 2.7))


BOX = (-34, -10, ZF - 24, 34, 54, ZF + 11)                                            # everything above lives in here


def build(module):
    global b
    b = module
    CLASHES.clear()
    shell()
    for room in (council, treasury, library, ballroom, bedroom, lounge):
        room()
    front()
    stairs()
    hall()
    gallery()
    office()
    archive()
    for name, x, y, z in (("council", -14, F1, ZF - 5), ("treasury", 14, F1, ZF - 5), ("vault", 20, F1, ZF - 15), ("hall of mayors", 0, F2, ZF - 19),
                          ("big library", -14, F2, ZF - 5), ("library gallery", -26, F2 + 5, ZF - 15), ("ballroom", 14, F2, ZF - 5), ("stage", 21, F2 + 1, ZF - 19),
                          ("office", 0, F3, ZF - 4), ("bedroom", -14, F3, ZF - 5), ("lounge", 14, F3, ZF - 5), ("balcony", 0, F3, ZF + 3)):
        b.PLACES.append((name, x, y, z))
    b.WARPS.append(("mansion", 0, 0, ZF + 18, 180))


def check(seen):
    """Can you walk most of every room, and does each door lead straight in?"""
    out = []
    rooms = [("hall", -10, 10, F1), ("gallery", -10, 10, F2), ("office", -10, 10, F3)] + [
        (n, *sorted((s * 13, s * 27)), y) for n, s, y in (("council", -1, F1), ("treasury", 1, F1), ("library", -1, F2), ("ballroom", 1, F2),
                                                         ("bedroom", -1, F3), ("lounge", 1, F3))]
    for name, x0, x1, y in rooms:
        free = [(x, z) for x in range(x0, x1 + 1) for z in range(ZF - 21, ZF - 2)
                if b.walk_in(b.get(x, y, z)) and b.walk_in(b.get(x, y + 1, z)) and b.height(b.get(x, y - 1, z)) is not None]
        lost = [p for p in free if (p[0] - b.X0, y - b.Y0, p[1] - b.Z0) not in seen]
        if lost:
            out.append(f"{name}: {len(lost)} of {len(free)} floor spots can't be reached, first {lost[0]}")
    for y in (F1, F2, F3):
        for x in (-11, 11):
            for dx in range(-3, 4):
                for z in (ZF - 4, ZF - 5, ZF - 6):
                    if not (b.walk_in(b.get(x + dx, y, z)) and b.walk_in(b.get(x + dx, y + 1, z))):
                        out.append(f"door at ({x}, {y}, {z}) is blocked by {b.get(x + dx, y, z)}")
    return out
