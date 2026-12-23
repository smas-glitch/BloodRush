package dev.bloodrush.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

/** Settings for the next waypoint and the chosen packs, kept in config/bloodrush-waypoints.json. Defaults are Odin's. */
final class WaypointConfig {
    static final int GREEN = 0xFF55FF55, RED = 0xFFFF5555, BLUE = 0xFF5555FF, GOLD = 0xFFFFAA00;

    Waypoint.Type type = Waypoint.Type.NONE;
    String color = Waypoint.hex(GREEN);
    boolean filled = false;
    boolean depthCheck = false;
    boolean useBlockSize = true;
    double sizeX = 1, sizeY = 1, sizeZ = 1;
    float titleScale = 1;
    String presetNone = Waypoint.hex(GREEN), presetNormal = Waypoint.hex(RED), presetSecret = Waypoint.hex(BLUE), presetEtherwarp = Waypoint.hex(GOLD);
    List<String> selectedPacks = new ArrayList<>();
    String editPack = "";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static WaypointConfig instance;

    static WaypointConfig get() {
        if (instance == null) instance = load();
        return instance;
    }

    int color() {
        return Waypoint.parseHex(color);
    }

    int presetFor(Waypoint.Type t) {
        return Waypoint.parseHex(switch (t) {
            case NONE -> presetNone;
            case NORMAL -> presetNormal;
            case SECRET -> presetSecret;
            case ETHERWARP -> presetEtherwarp;
        });
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("bloodrush-waypoints.json");
    }

    private static WaypointConfig load() {
        if (Files.exists(file())) {
            try (Reader in = Files.newBufferedReader(file())) {
                WaypointConfig read = GSON.fromJson(in, WaypointConfig.class);
                if (read != null) {
                    if (read.selectedPacks == null) read.selectedPacks = new ArrayList<>();
                    if (read.editPack == null) read.editPack = "";
                    if (read.type == null) read.type = Waypoint.Type.NONE;
                    return read;
                }
            } catch (Exception e) {
                LoggerFactory.getLogger("bloodrush").warn("Could not read the waypoint settings, using the defaults", e);
            }
        }
        return new WaypointConfig();
    }

    void save() {
        try (Writer out = Files.newBufferedWriter(file())) {
            GSON.toJson(this, out);
        } catch (Exception e) {
            LoggerFactory.getLogger("bloodrush").warn("Could not save the waypoint settings", e);
        }
    }
}
