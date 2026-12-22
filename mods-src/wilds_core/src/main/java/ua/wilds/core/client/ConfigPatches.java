package ua.wilds.core.client;

import net.neoforged.fml.loading.FMLPaths;
import ua.wilds.core.WildsCore;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

/**
 * Changes to other mods' client settings that also reach players who installed the pack before them (pack/overrides-initial
 * is copied only on the first install). Each patch runs once: config/wilds_core-patches.txt keeps the last version done.
 * Only the named values are replaced in place, so everything else the player set stays.
 *  1 (22.11): pinned quests in the middle of the right edge (under the minimap they covered its coordinates at GUI
 *             scales 1-2), Distant Horizons' start-up notes in chat off (garbage collector, memory, mod lists)
 *  2 (22.11): Jade's look-at tooltip in the journal theme (dark and gold), the mod's name in gold
 * Besides, on every start: the pack's server in the game's server list follows its current address (the provider
 * changes the home IP now and then; the launcher adds the new one but leaves the old, dead entry).
 */
public final class ConfigPatches {
    private static final int VERSION = 2;
    private static final String FLAG = "wilds_core-patches.txt";
    /** the pack server's address now, and the ones it had before (22.12: the provider gave the home a new IP) */
    private static final String SERVER = "178.27.192.88:25565";
    private static final java.util.Set<String> OLD_SERVERS = java.util.Set.of("178.24.162.35");

    private ConfigPatches() {}

    public static void run() {
        fixServerList();
        Path dir = FMLPaths.CONFIGDIR.get();
        int done = 0;
        try {
            Path flag = dir.resolve(FLAG);
            if (Files.exists(flag)) done = Integer.parseInt(Files.readString(flag).trim().split("\\s+")[0]);
        } catch (Exception ignored) {
        }
        if (done >= VERSION) return;
        try {
            if (done < 1) {
                set(dir.resolve("ftbquests-client.snbt"), "pinned_quests_pos", "\"right\"");
                set(dir.resolve("ftbquests-client.snbt"), "pinned_quests_inset_x", "6");
                set(dir.resolve("ftbquests-client.snbt"), "pinned_quests_inset_y", "0");
                Path dh = dir.resolve("DistantHorizons.toml");
                for (String k : new String[]{"showLowMemoryWarningOnStartup", "showReplayWarningOnStartup", "showModCompatibilityWarningsOnStartup",
                        "showHighVanillaRenderDistanceWarning", "showPoolInsufficientMemoryWarning", "showGarbageCollectorWarning",
                        "showSlowWorldGenSettingWarnings"})
                    set(dh, k, "false");
            }
            if (done < 2) {
                // Jade's look-at tooltip in the journal's dark and gold, the mod name in gold instead of blue
                Path jade = dir.resolve("jade").resolve("jade.json");
                set(jade, "\"activeTheme\"", "\"wilds:journal\",");
                set(jade, "\"color\"", "\"gold\"");
            }
            Files.writeString(dir.resolve(FLAG), VERSION + "\nWilds & Wanderers: client setting patches applied up to this version.\n");
        } catch (Exception ex) {
            WildsCore.LOG.warn("Wilds Core: could not patch client settings", ex);
        }
    }

    private static String host(String address) {
        String a = address == null ? "" : address.trim().toLowerCase(java.util.Locale.ROOT);
        return a.endsWith(":25565") ? a.substring(0, a.length() - 6) : a;
    }

    /** servers.dat: an entry with an old address of the pack's server gets the current one, or goes if that is listed already */
    private static void fixServerList() {
        Path file = FMLPaths.GAMEDIR.get().resolve("servers.dat");
        if (!Files.exists(file)) return;
        try {
            net.minecraft.nbt.CompoundTag root = net.minecraft.nbt.NbtIo.read(file);
            if (root == null) return;
            net.minecraft.nbt.ListTag list = root.getList("servers", net.minecraft.nbt.Tag.TAG_COMPOUND);
            boolean hasCurrent = false, changed = false;
            for (int i = 0; i < list.size(); i++) if (host(list.getCompound(i).getString("ip")).equals(host(SERVER))) hasCurrent = true;
            for (int i = list.size() - 1; i >= 0; i--) {
                net.minecraft.nbt.CompoundTag e = list.getCompound(i);
                if (!OLD_SERVERS.contains(host(e.getString("ip")))) continue;
                if (hasCurrent) list.remove(i);
                else { e.putString("ip", SERVER); hasCurrent = true; }
                changed = true;
            }
            if (!changed) return;
            root.put("servers", list);
            net.minecraft.nbt.NbtIo.write(root, file);
            WildsCore.LOG.info("Wilds Core: the pack's server in the server list now has its current address {}", SERVER);
        } catch (Exception ex) {
            WildsCore.LOG.warn("Wilds Core: could not update the server list", ex);
        }
    }

    /** key: value (SNBT) or key = value (TOML) on its own line; a file that does not exist yet is left to its mod */
    private static void set(Path file, String key, String value) throws java.io.IOException {
        if (!Files.exists(file)) return;
        String s = Files.readString(file, StandardCharsets.UTF_8);
        String t = Pattern.compile("(?m)^(\\s*" + Pattern.quote(key) + "\\s*[:=]\\s*)\\S.*$").matcher(s)
                .replaceAll(m -> java.util.regex.Matcher.quoteReplacement(m.group(1) + value));
        if (!t.equals(s)) Files.writeString(file, t, StandardCharsets.UTF_8);
    }
}
