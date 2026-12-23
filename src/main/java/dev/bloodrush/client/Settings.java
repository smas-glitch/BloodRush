package dev.bloodrush.client;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

/** The switches on the settings screen, kept in config/bloodrush.properties. */
enum Settings {
    ENABLED("Whole mod", "Turns everything on or off"),
    BLOOD_LINE("Blood line", "Red line to the Blood Room"),
    KEY_PATH("Key path", "Black line to the next starred mob or a dropped key"),
    MOB_OUTLINES("Mob outlines", "White outline around every starred mob in this room and the next one, and a box around dropped keys"),
    THROUGH_WALLS("Outlines through walls", "Shows the outlines and key boxes through walls"),
    KEY_TEXT("Key text", "Big text when your team gets a key"),
    KEY_SOUND("Key sound", "Sound when your team gets a key"),
    DOOR_HIGHLIGHT("Door highlight", "Box around every Wither and Blood door, seen through walls: red while locked, green when your team has the key"),
    WAYPOINTS("Dungeon waypoints", "Shows the waypoints of the chosen packs in the room you are in"),
    WAYPOINT_EDITS("Edit waypoints", "Right click a block to add or remove a waypoint in the pack you edit", false),
    WAYPOINT_TEXT_EDIT("Waypoint titles", "While editing, sneak and right click to give a waypoint a title", false),
    WAYPOINT_NO_DEPTH("Waypoints through walls", "Shows every waypoint through walls, even ones placed with a depth check", false),
    EDITOR_HUD("Editor HUD", "While editing, shows what you are placing or looking at", false);

    final String label;
    final String help;
    private final boolean byDefault;
    private boolean on;

    Settings(String label, String help) {
        this(label, help, true);
    }

    Settings(String label, String help, boolean byDefault) {
        this.label = label;
        this.help = help;
        this.byDefault = byDefault;
        this.on = byDefault;
    }

    boolean on() {
        return on;
    }

    void set(boolean value) {
        on = value;
        save();
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("bloodrush.properties");
    }

    static void load() {
        if (!Files.exists(file())) return;
        Properties stored = new Properties();
        try (Reader in = Files.newBufferedReader(file())) {
            stored.load(in);
        } catch (IOException | IllegalArgumentException e) {
            LoggerFactory.getLogger("bloodrush").warn("Could not read the settings, using the defaults", e);
        }
        for (Settings s : values()) s.on = Boolean.parseBoolean(stored.getProperty(s.name().toLowerCase(), Boolean.toString(s.byDefault)));
    }

    private static void save() {
        Properties stored = new Properties();
        for (Settings s : values()) stored.setProperty(s.name().toLowerCase(), Boolean.toString(s.on));
        try (Writer out = Files.newBufferedWriter(file())) {
            stored.store(out, "Blood Rush Trainer");
        } catch (IOException e) {
            LoggerFactory.getLogger("bloodrush").warn("Could not save the settings", e);
        }
    }
}
