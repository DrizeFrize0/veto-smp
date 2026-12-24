"""The 16 rentable wall houses and the 8 shops of the Frost Vault: what each looks like and what is inside.

Every house is the same 9 x 9 shell (house() in build_frost_vault.py) with its own walls, roof, door, room and yard.
A room is drawn as floor plans, one per height: seven rows from the door (top row) to the back wall, seven letters each,
north on the left. KEY says what a letter is; a house can add its own letters.

All furniture stays inside the 7 x 7 x 6 box u 1..7, h 0..5, v -3..3, because that box is what a tenant rents: it can be emptied
or put back without touching a wall, the floor, the roof or the lamp under the ridge.
"""
CLASHES = []                                                # furniture that was put on top of something else

KEY = {
    "B": "bookshelf", "b": "barrel[facing=up]", "C": "crafting_table", "c": "chest[facing={out}]", "F": "furnace[facing={out},lit=true]",
    "S": "smoker[facing={out},lit=true]", "A": "blast_furnace[facing={out},lit=true]", "h": "{c}_bed[facing={in},part=foot]", "H": "{c}_bed[facing={in},part=head]",
    "L": "lantern", "l": "lantern[hanging=true]", "i": "candle[candles=3,lit=true]", "p": "potted_fern", "r": "{c}_carpet", "R": "{d}_carpet",
    "T": "{wood}_slab[type=top]", "P": "{wood}_planks", "f": "{wood}_fence", "_": "{wood}_pressure_plate", "^": "{wood}_stairs[facing={out}]",
    "v": "{wood}_stairs[facing={in}]", "(": "{wood}_stairs[facing=north]", ")": "{wood}_stairs[facing=south]", "s": "{wood}_slab[type=bottom]",
    "#": "ladder[facing={out}]", "|": "stripped_{wood}_log[axis=y]", "W": "{c}_wool", "K": "water_cauldron[level=3]", "j": "jukebox", "n": "note_block",
    "w": "{c}_wall_banner[facing={out}]", "k": "cake", "D": "smithing_table", "a": "anvil[facing=north]", "g": "grindstone[face=floor,facing=north]",
    "y": "brewing_stand", "e": "enchanting_table", "t": "lectern[facing={out}]", "m": "cartography_table", "o": "composter", "x": "loom[facing={out}]",
    "E": "ender_chest[facing={out}]", "Z": "stonecutter[facing={out}]", "q": "potted_flowering_azalea_bush", "u": "potted_blue_orchid", "Y": "hay_block[axis=y]",
}


# Outside: chimney and yard pieces go on the ledge beside the house. (u, h, v, block); v = 5 and 6 are the yard, u = -1 is the front wall.
def chimney(v, body="bricks"):
    side = 5 if v > 0 else -5
    return [(6, h, side, body) for h in range(9)] + [(6, 9, side, "campfire[lit=true]")]


def boxes(plant, soil="moss_block"):
    """A flower box under each front window."""
    return [(-1, 0, v, soil) for v in (-3, 3)] + [(-1, 1, v, plant) for v in (-3, 3)]


def woodpile(v):
    s = 1 if v > 0 else -1
    return [(u, 0, 5 * s, "spruce_log[axis=x]") for u in (1, 2, 3)] + [(u, 0, 6 * s, "spruce_log[axis=x]") for u in (1, 2, 3)] + [
        (u, 1, 5 * s, "stripped_spruce_log[axis=x]") for u in (1, 2, 3)]


def tree(u, v, leaf="spruce_leaves[persistent=true]"):
    return [(u, h, v, "spruce_log[axis=y]") for h in range(2)] + [(u, 2, v, leaf), (u, 3, v, leaf)] + [
        (u + a, 1, v + c, leaf) for a, c in ((1, 0), (-1, 0), (0, 1), (0, -1))]


def garden(v, *plants):
    s = 1 if v > 0 else -1
    out = []
    for u in range(1, 6):
        out += [(u, 0, 5 * s, "moss_block"), (u, 1, 5 * s, plants[u % len(plants)])]
    return out


HOMES = [   # west 1-5 (level 1), west 6-8 (level 2), then the same for east
    dict(name="The Snug", feature="Everything a new player needs in one warm room", door="spruce", c="light_blue", d="white", wood="spruce",
         body="spruce_planks", trim="dark_oak", roof="deepslate_tile", floor="spruce_planks", glass="yellow", yard=chimney(1) + boxes("poppy") + woodpile(-1),
         plan=["p.....b/......C/.rrr..^/.rrr..f/.rrr..v/hrrr..F/Hb.c..F", "......L/......./......./......_/......./......./.i.....", None,
               "......./......./......./......./......./......./TTTTTTT"]),
    dict(name="The Forge", feature="Furnaces, blast furnaces, anvil and smithing table", door="waxed_copper", c="orange", d="gray", wood="dark_oak",
         body="stone_bricks", trim="dark_oak", roof="deepslate_brick", floor="polished_deepslate", glass="orange",
         yard=chimney(-1, "stone_bricks") + [(1, 0, 5, "raw_iron_block"), (2, 0, 5, "coal_block"), (3, 0, 5, "raw_iron_block"), (2, 1, 5, "raw_copper_block")],
         plan=["g.....b/......b/a.RRR../..RRR.D/h.RRR.Z/H.....C/FFAMAFF", "......L/......./......./......./......./......./...N...",
               "......./......./......./......./......./......./...N...", "......./......./......./......./......./......./XXXNXXX"],
         key={"M": "magma_block", "N": "bricks", "X": "brick_slab[type=top]"}),
    dict(name="The Farmhouse", feature="Hay loft over a kitchen, garden and composters", door="oak", c="yellow", d="lime", wood="oak",
         body="white_terracotta", trim="oak", roof="spruce", floor="oak_planks", glass="yellow",
         yard=garden(1, "poppy", "cornflower", "red_tulip") + [(2, 0, -5, "hay_block[axis=y]"), (3, 0, -5, "hay_block[axis=y]"), (2, 1, -5, "hay_block[axis=x]"),
                                                              (5, 0, -5, "composter")] + boxes("cornflower"),
         plan=["o.....q/o.....^/......T/....#.v/....|../S.....h/SKC..bH", "......./......./......i/....#../....|../......./.....L.",
               "......./......./......./....#../....|../......./.......", "......./......./......./....#../....|../......./.......",
               "......./......./......./....#../PPPPPPP/PPPPPPP/PPPPPPP", "......./......./......./......./.fff.f./.Y...Y./.YYLYY."]),
    dict(name="The Enchanter's Study", feature="Enchanting table with 15 bookshelves: level 30 enchants", door="warped", c="purple", d="black", wood="dark_oak",
         body="deepslate_bricks", trim="dark_oak", roof="warped", floor="dark_oak_planks", glass="purple",
         yard=[(1, 0, 5, "amethyst_block"), (2, 0, 5, "amethyst_block"), (2, 1, 5, "amethyst_cluster[facing=up]"), (3, 0, 5, "calcite"),
               (3, 1, 5, "amethyst_cluster[facing=up]"), (2, 0, -5, "bookshelf"), (3, 0, -5, "lectern[facing=north]")],
         plan=["b.....b/h.rrr../H.rrr.t/......./BB.e.BB/BB...BB/uBBBBBu", "i.....L/......./......./......./.B...B./.B...B./..BBB..", None,
               "......./......./......./......./......./......./TTTTTTT"]),
    dict(name="The Potion Den", feature="Three brewing stands, water and storage", door="crimson", c="magenta", d="purple", wood="crimson",
         body="purple_terracotta", trim="dark_oak", roof="purpur", floor="crimson_planks", glass="magenta",
         yard=[(1, 0, 5, "netherrack"), (2, 0, 5, "crimson_nylium"), (2, 1, 5, "shroomlight"), (3, 0, 5, "netherrack"), (2, 0, -5, "water_cauldron[level=3]"),
               (3, 0, -5, "barrel[facing=up]"), (3, 1, -5, "candle[candles=4,lit=true]")],
         plan=["K.....b/K.....b/..rrr../..rrr../h.rrr../H....../PPPPPPE", "......i/......L/......./......./......./......./yiyiyi.", None,
               "......./......./......./......./......./......./TTTTTTT"]),
    dict(name="The Fisher's Cabin", feature="A glowing aquarium along the whole wall", door="waxed_weathered_copper", c="cyan", d="light_blue", wood="spruce",
         body="prismarine_bricks", trim="spruce", roof="dark_prismarine", floor="spruce_planks", glass="light_blue",
         yard=[(1, 0, 5, "barrel[facing=up]"), (2, 0, 5, "barrel[facing=up]"), (1, 1, 5, "lantern"), (3, 0, 5, "dried_kelp_block"), (1, 0, -5, "spruce_fence"),
               (1, 1, -5, "spruce_fence"), (2, 1, -5, "spruce_fence"), (3, 1, -5, "spruce_fence"), (3, 0, -5, "spruce_fence")],
         plan=["b....GO/C....GG/^.rr.GO/f.rr.GG/v.rr.GO/c....GG/Hhb..GO", "L....I~/.....I*/.....I~/_....I*/.....I~/.....I*/..i..I~",
               ".....II/.....II/.....II/.....II/.....II/.....II/.....II"],
         key={"G": "prismarine_bricks", "O": "sea_lantern", "I": "light_blue_stained_glass", "~": "water", "*": "seagrass",
              "h": "cyan_bed[facing=north,part=foot]", "H": "cyan_bed[facing=north,part=head]"}),
    dict(name="The Music Box", feature="Jukebox, note blocks and a small stage", door="cherry", c="pink", d="magenta", wood="cherry",
         body="pink_terracotta", trim="cherry", roof="cherry", floor="cherry_planks", glass="pink",
         yard=[(2, 0, 5, "note_block"), (3, 0, 5, "note_block"), (3, 1, 5, "note_block"), (1, 0, -5, "jukebox")] + boxes("potted_pink_tulip", "cherry_planks")
         + tree(4, -6, "cherry_leaves[persistent=true]"),
         plan=["q.....b/.^.^..h/......H/..rrr../sssssss/PPPPPPP/PPPPPPP", "......L/......./......./......./......./.n...n./L..j..L", None,
               "......./......./......./......./......./......./WWWWWWW"]),
    dict(name="The Observatory", feature="Bed under the ridge, map room below", door="waxed_oxidized_copper", c="blue", d="yellow", wood="dark_oak",
         body="blue_terracotta", trim="dark_oak", roof="warped", floor="polished_diorite", glass="blue",
         yard=[(2, 0, 5, "polished_diorite"), (2, 1, 5, "polished_diorite"), (2, 2, 5, "lightning_rod[facing=up]"), (4, 0, 5, "bookshelf"), (2, 0, -5, "sea_lantern"),
               (3, 0, -5, "polished_diorite")],
         plan=["u.....B/......B/.rr...t/.rr.#../....|../B.....c/BmBPBbC", "......L/......./......./....#../....|../B....../B..i.L.",
               "......./......./......./....#../....|../B....../B......", "......./......./......./....#../....|../B....../BTTTTT.",
               "......./......./......./....#../PPPPPPP/PPPPPPP/PPPPPPP", "......./......./......./......./.fff.f./..h..L./..H.b.."]),
    dict(name="The Cook's Kitchen", feature="Four smokers and a table for six", door="birch", c="red", d="white", wood="birch",
         body="calcite", trim="birch", roof="brick", floor="birch_planks", glass="yellow", yard=chimney(1) + garden(-1, "red_tulip", "poppy"),
         plan=["b.....q/C.^^^../..TTT../h.vvv../H....../......./SSPKPSS", "L....../......./..i.k../......./......./......./..p.p..", None,
               "......./......./......./......./......./......./TTTTTTT"]),
    dict(name="The Trader's Store", feature="32 barrels and 3 chests: storage on every wall", door="waxed_exposed_copper", c="brown", d="orange", wood="oak",
         body="mud_bricks", trim="dark_oak", roof="oak", floor="oak_planks", glass="orange",
         yard=[(1, 0, 5, "barrel[facing=up]"), (2, 0, 5, "barrel[facing=up]"), (3, 0, 5, "barrel[facing=up]"), (2, 1, 5, "barrel[facing=up]"),
               (2, 0, -5, "hay_block[axis=x]"), (3, 0, -5, "brown_wool"), (4, 0, -5, "white_wool")],
         plan=["1.....2/1.....2/1.RRR.2/1.RRR.2/h.RRR.2/H.....2/bc3c3cb", "1.....2/1.....2/......./1.....2/......./......2/L.3.3.L",
               "1.....2/1.....2/......./1.....2/......./......2/..3.3.."],
         key={"1": "barrel[facing=south]", "2": "barrel[facing=north]", "3": "barrel[facing={out}]"}),
    dict(name="The Greenhouse", feature="Glass walls and flowers everywhere, inside and out", door="jungle", c="lime", d="green", wood="jungle",
         body="lime_stained_glass", trim="jungle", roof="prismarine_brick", floor="moss_block", glass="white",
         yard=garden(1, "cornflower", "allium", "poppy") + garden(-1, "red_tulip", "allium"),
         plan=["G.....q/A.....M/G..r..A/M..r..G/h..r..M/H.....G/MKo.CbM", "......./......q/......./q....../......q/......./q....L.", None, None, None,
               "V.....V/......./V.....V/......./V.....V/......./V..V..V"],
         key={"G": "flowering_azalea", "A": "azalea", "M": "moss_block", "V": "flowering_azalea_leaves[persistent=true]"}),
    dict(name="The Bunkhouse", feature="Beds for four: rent it with your clan", door="mangrove", c="red", d="black", wood="mangrove",
         body="stripped_mangrove_log[axis=y]", trim="mangrove", roof="mangrove", floor="mangrove_planks", glass="red",
         yard=[(1, 0, 5, "target"), (1, 1, 5, "target"), (3, 0, 5, "hay_block[axis=x]"), (2, 0, -5, "campfire[lit=true]"), (4, 0, -5, "mangrove_stairs[facing={in}]")],
         plan=["b.....b/......./^.....^/T..R..T/v..R..v/h.hRh.h/HbHEHbH", "L.....L/......./......./i.....i/......./......./.i...i.", None,
               "......./......./......./......./......./......./W.W.W.W"]),
    dict(name="The Nether Lounge", feature="Deep sofas, warm lights and a bar", door="dark_oak", c="red", d="orange", wood="crimson",
         body="polished_blackstone_bricks", trim="dark_oak", roof="red_nether_brick", floor="polished_blackstone", glass="red",
         yard=[(1, 0, 5, "magma_block"), (2, 0, 5, "blackstone"), (3, 0, 5, "magma_block"), (2, 1, 5, "soul_lantern"), (2, 0, -5, "crimson_nylium"),
               (2, 1, -5, "crimson_fungus"), (4, 0, -5, "crimson_nylium"), (4, 1, -5, "shroomlight")],
         plan=["O.....O/......./(.RRR../(.RfR.h/(.RRR.H/......b/OPPPP.O", "......./......./......./..._.../......./......i/.ikLy..", None,
               "......./......./......./......./......./......./TTTTTTT"],
         key={"O": "shroomlight", "(": "red_nether_brick_stairs[facing=north]"}),
    dict(name="The Little Palace", feature="Your own throne, gold trim and an ender chest", door="acacia", c="yellow", d="red", wood="acacia",
         body="quartz_bricks", trim="acacia", roof="quartz", floor="smooth_quartz", glass="yellow",
         yard=[(u, 0, v, "quartz_pillar[axis=y]") for u in (1, 3) for v in (-5, 5)] + [(u, 1, v, "gold_block") for u in (1, 3) for v in (-5, 5)]
         + [(u, 2, v, "lantern") for u in (1, 3) for v in (-5, 5)] + boxes("potted_blue_orchid", "gold_block"),
         plan=["Q..R..Q/...R.../...R.../Q..R..Q/h..R..E/H..R..C/uGGXGGc", "Q.....Q/......./......./Q.....Q/......./......./.iG.Gi.",
               "L.....L/......./......./L.....L/......./......./..L.L.."],
         key={"Q": "quartz_pillar[axis=y]", "G": "gold_block", "X": "red_nether_brick_stairs[facing={in}]"}),
    dict(name="The Ice House", feature="Cut from the glacier, lit from inside the ice", door="pale_oak", c="light_blue", d="white", wood="pale_oak",
         body="packed_ice", trim="pale_oak", roof="prismarine_brick", floor="snow_block", glass="light_blue",
         yard=[(2, 0, 5, "snow_block"), (2, 1, 5, "snow_block"), (2, 2, 5, "carved_pumpkin[facing={out}]"), (4, 0, 5, "blue_ice"), (2, 0, -5, "blue_ice"),
               (3, 0, -5, "packed_ice"), (3, 1, -5, "blue_ice"), (3, 2, -5, "sea_lantern")],
         plan=["O.....O/......./^.RRR.C/T.RRR.b/v.RRR.c/I..h..I/OI.H.IO", "I.....I/......./......./i.....L/......./......./I.....I"],
         key={"O": "sea_lantern", "I": "blue_ice"}),
    dict(name="The Penthouse", feature="Two floors: lounge below, king bed upstairs", door="bamboo", c="black", d="white", wood="bamboo",
         body="white_concrete", trim="dark_oak", roof="deepslate_tile", floor="polished_blackstone", glass="black",
         yard=[(u, 0, 5, "white_concrete") for u in (1, 3)] + [(u, 1, 5, "potted_bamboo") for u in (1, 3)] + [(u, 0, -5, "smooth_quartz") for u in (1, 2, 3)]
         + [(2, 1, -5, "lantern")],
         plan=["Q.....q/(RRR.../(RfR.../(RRR#../....|../S.....c/KSCPPbE", "u....../......./.._..../....#../....|../......./...uL..",
               "......./......./......./....#../....|../......./.......", "......./......./......./....#../....|../......./.......",
               "......./......./......./....#../PPPPPPP/PPPPPPP/PPPPPPP", "......./......./......./......./.fff.f./.Lhh.../..HH..."],
         key={"Q": "white_concrete", "(": "smooth_quartz_stairs[facing=north]"}),
]

SHOPS = {
    "tavern": dict(wood="spruce", c="red", d="brown", plan=[
        "^.....^/T.....T/v.....v/PPPPPP./......./......./1.1.1.1", "......./i.....i/......./L.k..i./......./......./1.1.1.1", "......./......./......./......./......./......./1.1.1.1"], key={"1": "barrel[facing={out}]"}),
    "bakery": dict(wood="birch", c="white", d="orange", plan=[
        "Y.....p/......Y/......./PPP.PPP/......C/b.....K/SSNFNSS", "......./......L/......./k.k.k.k/......./i....../N..N..N", "......./......./......./......./......./......./N..N..N"], key={"N": "bricks"}),
    "library": dict(wood="dark_oak", c="red", d="purple", plan=[
        "B.....B/^..r..^/T..r..T/v..r..v/B.....B/e.....t/BBBBBBB", "B.....B/......./i.....i/......./......./......./B..B..B", "B.....B/......./......./......./......./......./B..B..B", "......./......./......./......./......./......./BBBBBBB"]),
    "post": dict(wood="spruce", c="red", d="white", plan=[
        "W.....O/......O/......./PPP.PPP/......./b.....m/1212121", "......./......./......./L.i.i.L/......./......./2..1..2", "......./......./......./......./......./......./1..2..1", "......./......./......./......./......./......./2121212"],
        key={"1": "barrel[facing={out}]", "2": "chiseled_bookshelf[facing={out}]", "O": "brown_wool"}),
    "crates": dict(wood="dark_oak", c="yellow", d="purple", plan=[
        "G.....G/..RRR../3.RRR.4/..RRR../G.....G/......./M5G.G5M", "L.....L/......./......./......./L.....L/......./Uc...cU"],
        key={"G": "gold_block", "M": "amethyst_block", "U": "amethyst_cluster[facing=up]", "3": "ender_chest[facing=south]", "4": "ender_chest[facing=north]", "5": "raw_gold_block"}),
    "smithy": dict(wood="spruce", c="gray", d="orange", plan=[
        "I.....g/......./a.....D/PPP.PPP/......Z/K.....V/AANMNAA", "......./......./......./L.....L/......./......./N.N.N.N", "......./......./......./......./......./......./N..N..N"],
        key={"I": "iron_block", "N": "bricks", "M": "magma_block", "V": "lava_cauldron"}),
    "fish": dict(wood="spruce", c="light_blue", d="cyan", plan=[
        "b.....b/......b/......./PPP.PPP/......./K.....O/OKK.KKO", "i....../......./......./1.2.2.1/......./......./.......", None, "......./......./......./......./......./......./TTTTTTT"],
        key={"O": "dried_kelp_block", "1": "light_blue_carpet", "2": "cyan_carpet"}),
    "tailor": dict(wood="birch", c="pink", d="white", plan=[
        "x.....W/..RRR.O/..RRR../PPP.PPP/......./x.....x/1234567", "......./......./......./i.....L/......./......./3..1..5", "......./......./......./......./......./......./5..3..7", "......./......./......./......./......./......./7654321"],
        key={**{str(i + 1): c + "_wool" for i, c in enumerate(("red", "orange", "yellow", "lime", "light_blue", "purple", "magenta"))}, "O": "white_wool"}),
}


def furnish(at, get, look, where):
    """Puts the plans into the room. at(u, h, v, block) writes, get(u, h, v) reads."""
    key = {**KEY, **look.get("key", {})}
    pieces = []
    for h, plan in enumerate(look["plan"]):
        for u, row in enumerate(plan.split("/") if plan else (), 1):
            assert len(row) == 7 and u <= 7, f"{where}: plan {h}, row {u} is '{row}'"
            pieces += [(u, h, v, key[c]) for v, c in enumerate(row, -3) if c != "."]
    for u, h, v, block in pieces:
        if get(u, h, v) != "air":
            CLASHES.append(f"{where}: {block} on top of {get(u, h, v)} at u {u}, h {h}, v {v}")
        block = block.replace("{c}", look["c"]).replace("{d}", look["d"]).replace("{wood}", look["wood"])
        at(u, h, v, block.replace("bamboo_log", "bamboo_block"))
    if "yard" in look and "glass" not in look["body"]:                              # a banner between the side windows
        for v, f in ((-3, "south"), (3, "north")):
            if get(4, 2, v) == "air" and get(4, 1, v) == "air":
                at(4, 2, v, f"{look['c']}_wall_banner[facing={f}]")


def write_yaml(path, homes):
    out = ["# The 16 rentable houses in the Frost Vault. Written by spawn/build_frost_vault.py, do not edit by hand.",
           "# Whole blocks, counted from hub.center (the spawn point). min..max is the room a tenant can build in: only furniture is in it.", "homes:"]
    for key, h in homes.items():
        out += [f"  {key}:", f"    name: \"{h['name']}\"", f"    feature: \"{h['feature']}\"", f"    tier: {h['tier']}"]
        out += [f"    {k}: [{', '.join(str(int(v)) for v in h[k])}]" for k in ("min", "max", "door", "sign", "spawn")]
        out.append(f"    yaw: {h['yaw']}")
    path.write_text("\n".join(out) + "\n", encoding="utf-8")
