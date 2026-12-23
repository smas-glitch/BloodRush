package dev.bloodrush.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

/** One JSON file per pack in config/bloodrush/dungeon-waypoints, like Odin's WaypointPackFileUtils (BSD 3-Clause). */
final class WaypointPacks {
    private WaypointPacks() {}

    static Path folder() {
        return FabricLoader.getInstance().getConfigDir().resolve("bloodrush").resolve("dungeon-waypoints");
    }

    private static Path file(String name) {
        return folder().resolve(name + ".json");
    }

    private static void prepare() {
        try {
            Files.createDirectories(folder());
            if (names().isEmpty()) Files.writeString(file("default"), WaypointCodec.toJson(Map.of()));
        } catch (Exception e) {
            LoggerFactory.getLogger("bloodrush").warn("Could not prepare the waypoint folder", e);
        }
    }

    private static List<String> names() {
        List<String> out = new ArrayList<>();
        try (Stream<Path> files = Files.list(folder())) {
            files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json")).map(n -> n.substring(0, n.length() - 5)).sorted().forEach(out::add);
        } catch (Exception ignored) {
            // no folder yet
        }
        return out;
    }

    static List<String> list() {
        prepare();
        return names();
    }

    static Map<String, List<Waypoint>> load(String name) {
        prepare();
        try {
            return Files.exists(file(name)) ? WaypointCodec.fromJson(Files.readString(file(name))) : new LinkedHashMap<>();
        } catch (Exception e) {
            LoggerFactory.getLogger("bloodrush").warn("Could not read waypoint pack " + name, e);
            return new LinkedHashMap<>();
        }
    }

    static void save(String name, Map<String, List<Waypoint>> pack) {
        prepare();
        try {
            Files.writeString(file(name), WaypointCodec.toJson(pack));
        } catch (Exception e) {
            LoggerFactory.getLogger("bloodrush").warn("Could not save waypoint pack " + name, e);
        }
    }

    /** @return an error to show, or null if it worked */
    static String create(String name) {
        prepare();
        if (!valid(name)) return "Invalid pack name!";
        if (Files.exists(file(name))) return "Pack '" + name + "' already exists!";
        save(name, Map.of());
        return null;
    }

    static String delete(String name) {
        if (names().size() <= 1) return "Cannot delete the only pack!";
        try {
            if (!Files.deleteIfExists(file(name))) return "Pack '" + name + "' does not exist!";
        } catch (Exception e) {
            return "Failed to delete pack!";
        }
        return null;
    }

    static String rename(String from, String to) {
        if (!valid(to)) return "Invalid pack name!";
        if (!Files.exists(file(from))) return "Pack '" + from + "' does not exist!";
        if (Files.exists(file(to))) return "Pack '" + to + "' already exists!";
        try {
            Files.move(file(from), file(to));
        } catch (Exception e) {
            return "Failed to rename pack!";
        }
        return null;
    }

    private static boolean valid(String name) {
        return !name.isBlank() && name.matches("[^\\\\/:*?\"<>|.]+") && name.equals(name.trim());
    }
}
