package io.github.drizefrize0.vetocore.setup;

import io.github.drizefrize0.vetocore.houses.Houses;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * /vetosetup patch list | &lt;name&gt; | all [confirm]: pastes hub patches (plugins/VetoCore/patches/*.schem, copied
 * there by configure.py) at hub.center, the spawn point the hub was pasted from. No WorldEdit, no standing in
 * the right spot. Air is pasted too, so removed trees really go. Spread over ticks so the server doesn't freeze.
 */
public final class PatchPaster {

    private static final int PER_TICK = 30_000;

    private final JavaPlugin plugin;
    private final Supplier<Location> hubCenter;
    private final Supplier<Houses.SkipBlocks> keep;
    private Houses.SkipBlocks skip;
    private int kept;
    private boolean busy;

    /** keep: blocks a paste must leave alone (rented houses). Asked once per paste. */
    public PatchPaster(JavaPlugin plugin, Supplier<Location> hubCenter, Supplier<Houses.SkipBlocks> keep) {
        this.plugin = plugin;
        this.keep = keep;
        this.hubCenter = hubCenter;
    }

    private Path dir() {
        return plugin.getDataFolder().toPath().resolve("patches");
    }

    public void command(CommandSender sender, String[] args) {
        if (args.length < 2 || args[1].equalsIgnoreCase("list")) {
            list(sender);
            return;
        }
        Location center = hubCenter.get();
        if (center == null) {
            sender.sendMessage(Component.text("hub.center isn't set. Stand on the spawn point and run /vetosetup hub first.", NamedTextColor.RED));
            return;
        }
        String which = args[1].toLowerCase(java.util.Locale.ROOT);
        if (!which.equals("all") && !which.matches("[a-z0-9-]{1,40}")) {
            sender.sendMessage(Component.text("Patch names are letters, digits and -.", NamedTextColor.RED));
            return;
        }
        List<String> names = which.equals("all") ? SpongeSchematic.HUB_PATCHES : List.of(which);
        for (String n : names) {
            if (!Files.isRegularFile(dir().resolve(n + ".schem"))) {
                sender.sendMessage(Component.text("No patches/" + n + ".schem. Run configure.py to copy the patches.", NamedTextColor.RED));
                return;
            }
        }
        if (args.length < 3 || !args[2].equalsIgnoreCase("confirm")) {
            sender.sendMessage(Component.text("This overwrites the world around the hub with: " + String.join(", ", names)
                    + " (at hub.center " + center.getBlockX() + " " + center.getBlockY() + " " + center.getBlockZ()
                    + "). Take a backup first. Then: /vetosetup patch " + which + " confirm", NamedTextColor.GOLD));
            return;
        }
        if (busy) {
            sender.sendMessage(Component.text("A paste is already running.", NamedTextColor.RED));
            return;
        }
        List<Job> jobs = new ArrayList<>();
        for (String n : names) {
            try (InputStream in = Files.newInputStream(dir().resolve(n + ".schem"))) {
                jobs.add(new Job(n, SpongeSchematic.read(in)));
            } catch (IOException e) {
                sender.sendMessage(Component.text("Can't read " + n + ".schem: " + e.getMessage(), NamedTextColor.RED));
                return;
            }
        }
        busy = true;
        skip = keep.get();
        kept = 0;
        run(sender, center, jobs, 0, 0, new int[1], new java.util.TreeSet<>());
    }

    private record Job(String name, SpongeSchematic schem) {
    }

    private void run(CommandSender sender, Location center, List<Job> jobs, int jobIdx, int start, int[] bad,
                     java.util.Set<String> unknown) {
        if (jobIdx >= jobs.size()) {
            busy = false;
            if (!unknown.isEmpty()) {
                plugin.getLogger().warning("Patch paste skipped unknown blocks: " + String.join(", ", unknown));
            }
            sender.sendMessage(Component.text("Patches pasted" + (bad[0] > 0 ? " (" + bad[0] + " unknown blocks skipped: "
                    + String.join(", ", unknown) + ")" : "")
                    + (kept > 0 ? ". Rented houses were left alone (" + kept + " blocks)" : "")
                    + ". Now stand on the spawn point and run /vetosetup hub, then /showcase reload.", NamedTextColor.AQUA));
            return;
        }
        Job job = jobs.get(jobIdx);
        SpongeSchematic s = job.schem();
        if (start == 0) {
            sender.sendMessage(Component.text("Pasting " + job.name() + " (" + s.volume() + " blocks)...", NamedTextColor.GRAY));
        }
        World world = center.getWorld();
        int bx = center.getBlockX() + s.offsetX(), by = center.getBlockY() + s.offsetY(), bz = center.getBlockZ() + s.offsetZ();
        BlockData[] cache = new BlockData[s.palette().size()];
        int end = Math.min(s.volume(), start + PER_TICK);
        for (int i = start; i < end; i++) {
            int x = i % s.width();
            int z = (i / s.width()) % s.length();
            int y = i / (s.width() * s.length());
            int idx = s.blocks()[i];
            BlockData data = cache[idx];
            if (data == null) {
                try {
                    data = Bukkit.createBlockData(s.palette().get(idx));
                } catch (IllegalArgumentException e) {
                    bad[0]++;
                    unknown.add(s.palette().get(idx));
                    continue;
                }
                cache[idx] = data;
            }
            int wy = by + y;
            if (wy < world.getMinHeight() || wy >= world.getMaxHeight()) {
                continue;
            }
            if (skip.test(bx + x, wy, bz + z)) {
                kept++;
                continue;
            }
            world.getBlockAt(bx + x, wy, bz + z).setBlockData(data, false);
        }
        boolean done = end >= s.volume();
        Bukkit.getScheduler().runTaskLater(plugin, () -> run(sender, center, jobs, done ? jobIdx + 1 : jobIdx,
                done ? 0 : end, bad, unknown), 1L);
    }

    private void list(CommandSender sender) {
        List<String> found = new ArrayList<>();
        if (Files.isDirectory(dir())) {
            try (Stream<Path> files = Files.list(dir())) {
                files.map(p -> p.getFileName().toString()).filter(f -> f.endsWith(".schem"))
                        .map(f -> f.substring(0, f.length() - 6)).sorted().forEach(found::add);
            } catch (IOException ignored) {
                // shown as none below
            }
        }
        sender.sendMessage(Component.text("Hub patches: " + (found.isEmpty() ? "none (run configure.py)" : String.join(", ", found))
                + ". /vetosetup patch <name|all> pastes at hub.center.", NamedTextColor.AQUA));
    }
}
