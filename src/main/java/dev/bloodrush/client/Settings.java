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
    KEY_SOUND("Key sound", "Sound when your team gets a key");

    final String label;
    final String help;
    private boolean on = true;

    Settings(String label, String help) {
        this.label = label;
        this.help = help;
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
        for (Settings s : values()) s.on = Boolean.parseBoolean(stored.getProperty(s.name().toLowerCase(), "true"));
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
