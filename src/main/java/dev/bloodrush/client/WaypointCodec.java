package dev.bloodrush.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Reads and writes waypoint packs in Odin's JSON format, and Odin's share strings (gzip + Base64).
 * Field names, old field names and the colour format follow Odin's DungeonWaypointConfig (BSD 3-Clause).
 */
public final class WaypointCodec {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private WaypointCodec() {}

    public static String toJson(Map<String, List<Waypoint>> pack) {
        JsonObject root = new JsonObject();
        pack.forEach((room, list) -> {
            if (list.isEmpty()) return;
            JsonArray array = new JsonArray();
            for (Waypoint w : list) array.add(write(w));
            root.add(room, array);
        });
        return GSON.toJson(root);
    }

    public static Map<String, List<Waypoint>> fromJson(String json) {
        Map<String, List<Waypoint>> pack = new LinkedHashMap<>();
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        for (Map.Entry<String, JsonElement> room : root.entrySet()) {
            List<Waypoint> list = new ArrayList<>();
            for (JsonElement w : room.getValue().getAsJsonArray()) list.add(read(w.getAsJsonObject()));
            pack.put(room.getKey(), list);
        }
        return pack;
    }

    /** The string Odin's /dwp export puts on the clipboard. */
    public static String encode(Map<String, List<Waypoint>> pack) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
            gzip.write(toJson(pack).getBytes(StandardCharsets.UTF_8));
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    /** Plain JSON or an Odin share string. Returns null if it is neither. */
    public static Map<String, List<Waypoint>> decode(String input) {
        String text = input.trim();
        try {
            if (!text.startsWith("{")) {
                try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(text)))) {
                    text = new String(gzip.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
            return fromJson(text);
        } catch (Exception e) {
            return null;
        }
    }

    private static JsonObject write(Waypoint w) {
        JsonObject o = new JsonObject();
        JsonObject pos = new JsonObject();
        pos.addProperty("x", w.x);
        pos.addProperty("y", w.y);
        pos.addProperty("z", w.z);
        o.add("blockPos", pos);
        o.addProperty("color", "#" + Waypoint.hex(w.color));
        o.addProperty("filled", w.filled);
        o.addProperty("depth", w.depth);
        JsonObject box = new JsonObject();
        String[] names = {"minX", "minY", "minZ", "maxX", "maxY", "maxZ"};
        for (int i = 0; i < 6; i++) box.addProperty(names[i], w.box[i]);
        o.add("aabb", box);
        if (w.title != null) o.addProperty("title", w.title);
        if (w.type != null) o.addProperty("type", w.type.name());
        return o;
    }

    private static Waypoint read(JsonObject o) {
        int x, y, z;
        if (o.has("blockPos")) {
            JsonObject p = o.getAsJsonObject("blockPos");
            if (p.has("field_11173")) { // old mapping names
                x = p.get("field_11175").getAsInt();
                y = p.get("field_11174").getAsInt();
                z = p.get("field_11173").getAsInt();
            } else {
                x = p.get("x").getAsInt();
                y = p.get("y").getAsInt();
                z = p.get("z").getAsInt();
            }
        } else {
            x = o.get("x").getAsInt();
            y = o.get("y").getAsInt();
            z = o.get("z").getAsInt();
        }
        int color = Waypoint.parseHex(o.get("color").getAsString().substring(1));
        double[] box = box(o.getAsJsonObject("aabb"));
        String title = o.has("title") && !o.get("title").isJsonNull() ? o.get("title").getAsString() : null;
        Waypoint.Type type = null;
        if (o.has("type") && !o.get("type").isJsonNull()) {
            try {
                type = Waypoint.Type.valueOf(o.get("type").getAsString());
            } catch (IllegalArgumentException ignored) {
                // unknown type: keep it untyped, like Odin
            }
        }
        if (type == null && o.has("secret") && o.get("secret").getAsBoolean()) type = Waypoint.Type.SECRET;
        return new Waypoint(x, y, z, color, o.get("filled").getAsBoolean(), o.get("depth").getAsBoolean(), box, title, type);
    }

    private static double[] box(JsonObject b) {
        String[][] names = {{"minX", "minY", "minZ", "maxX", "maxY", "maxZ"},
            {"field_1323", "field_1322", "field_1321", "field_1320", "field_1325", "field_1324"},
            {"field_72340_a", "field_72338_b", "field_72339_c", "field_72336_d", "field_72337_e", "field_72334_f"}};
        if (b != null) for (String[] set : names) {
            if (!b.has(set[0])) continue;
            double[] out = new double[6];
            for (int i = 0; i < 6; i++) out[i] = b.get(set[i]).getAsDouble();
            return out;
        }
        return new double[6];
    }
}
