"""The WorldGuard region around the spawn, shared by both hub generators (build_xmas_hub.py, build_frost_vault.py).

WorldGuard already stops non-members from breaking, placing, opening chests, using doors and touching item frames or
armor stands. The flags below cover what that leaves open: fights, mobs, explosions, liquids, and blocks that change
by themselves. Staff who build at spawn have worldguard.region.bypass.*, so the flags don't stop them.
"""

DENY = [
    # Players
    "pvp", "fall-damage", "firework-damage", "potion-splash", "natural-hunger-drain", "item-drop",
    "enderpearl", "chorus-fruit-teleport",      # no glitching into closed rooms
    "sleep", "respawn-anchors",                 # nobody's bed spawn is in the hub
    # Mobs
    "mob-spawning", "mob-damage", "enderman-grief", "ravager-grief", "snowman-trails",
    # Explosions, fire, liquids
    "creeper-explosion", "ghast-fireball", "wither-damage", "enderdragon-block-damage", "other-explosion", "tnt",
    "wind-charge-burst", "breeze-charge-explosion", "entity-painting-destroy", "entity-item-frame-destroy",
    "fire-spread", "lava-fire", "lighter", "lightning", "water-flow", "lava-flow",
    # The build stays as it was built
    "pistons", "block-trampling", "use-dripleaf", "leaf-decay", "ice-form", "ice-melt", "frosted-ice-form",
    "snow-fall", "snow-melt", "mushroom-growth", "grass-growth", "mycelium-spread", "vine-growth", "rock-growth",
    "sculk-growth", "crop-growth", "soil-dry", "coral-fade", "copper-fade", "moisture-change",
]


def region_lines(pos1, pos2, greeting="", allow=(), deny=()):
    """hub-commands lines that make the region. pos1/pos2 are "x,y,z" corners with the %x% placeholders in them.
    VetoCore draws the welcome (hub/SpawnWelcome), so by default WorldGuard's plain greeting is taken away: no value = remove."""
    out = ["# --- WorldGuard spawn region (you make the selection, so these run as you) ---",
           f"player: //pos1 {pos1}", f"player: //pos2 {pos2}",
           "player: /rg define spawn", "player: /rg redefine spawn",
           "# The same area from bedrock to the sky, so nobody builds over the hub or digs in from below.",
           "player: //expand vert", "player: /rg define spawn-outer", "player: /rg redefine spawn-outer", "player: //sel",
           "rg setpriority -w %world% spawn-outer -1"]
    out += [f"rg flag -w %world% spawn {flag} deny" for flag in [*DENY, *deny]]
    out += [f"rg flag -w %world% spawn {flag} allow" for flag in allow]
    return out + ["rg flag -w %world% spawn time-lock 18000", "rg flag -w %world% spawn weather-lock clear",
                  f"rg flag -w %world% spawn greeting-title {greeting}".rstrip()]
