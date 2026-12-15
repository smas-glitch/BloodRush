package dev.bloodrush.core;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How many Wither and Blood Keys the team holds. Pickups and openings are counted twice, from chat
 * and from what happens in the world, and the higher count wins: either source may be missing.
 */
public final class KeyTracker {
    private static final Pattern PICKUP = Pattern.compile("RIGHT CLICK on .*(WITHER|BLOOD) door.* to open it\\. This key can only be used to open (\\d+) door", Pattern.CASE_INSENSITIVE);
    private static final Pattern WITHER_OPENED = Pattern.compile("^(?:\\[[^]]+] )?\\w+ opened a WITHER door!$");

    private static final class Count {
        int chatPickups, worldPickups, chatOpened, worldOpened;
    }

    private final Map<DoorType, Count> counts = new EnumMap<>(DoorType.class);
    private final Set<Door> seenClosed = new HashSet<>();

    public KeyTracker() {
        reset();
    }

    public void reset() {
        counts.put(DoorType.WITHER, new Count());
        counts.put(DoorType.BLOOD, new Count());
        seenClosed.clear();
    }

    public static String plain(String text) {
        return text.replaceAll("§.", "").trim();
    }

    /** The door a dropped key opens, or null if the name is not a key. */
    public static DoorType keyType(String name) {
        return switch (plain(name)) {
            case "Wither Key" -> DoorType.WITHER;
            case "Blood Key" -> DoorType.BLOOD;
            default -> null;
        };
    }

    public void onChat(String message) {
        String text = plain(message);
        Matcher pickup = PICKUP.matcher(text);
        if (pickup.find()) {
            counts.get(pickup.group(1).equalsIgnoreCase("WITHER") ? DoorType.WITHER : DoorType.BLOOD).chatPickups += Integer.parseInt(pickup.group(2));
        } else if (WITHER_OPENED.matcher(text).matches()) {
            counts.get(DoorType.WITHER).chatOpened++;
        } else if (text.equals("The BLOOD DOOR has been opened!")) {
            counts.get(DoorType.BLOOD).chatOpened++;
        }
    }

    /** A dropped key disappeared next to a player. */
    public void onKeyTaken(DoorType type) {
        counts.get(type).worldPickups++;
    }

    /** Call regularly with every locked door that is loaded. */
    public void onDoor(Door door, boolean closed) {
        if (closed) seenClosed.add(door);
        else if (seenClosed.remove(door)) counts.get(door.type()).worldOpened++;
    }

    public int held(DoorType type) {
        Count count = counts.get(type);
        return Math.max(0, Math.max(count.chatPickups, count.worldPickups) - Math.max(count.chatOpened, count.worldOpened));
    }
}
