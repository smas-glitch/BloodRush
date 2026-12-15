package dev.bloodrush.core;

import java.util.Locale;

/**
 * The trainer reveals parts of the map the player has not explored, so it must stay off on Hypixel.
 * Checks the address and the server brand, because Hypixel can be joined through other addresses.
 */
public final class ServerGate {
    private ServerGate() {}

    public static boolean isAllowed(String address, String brand) {
        if (brand != null && brand.toLowerCase(Locale.ROOT).contains("hypixel")) return false;
        if (address == null) return true; // singleplayer
        String host = address.trim().toLowerCase(Locale.ROOT);
        int colon = host.indexOf(':');
        if (colon >= 0) host = host.substring(0, colon);
        while (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        for (String blocked : new String[]{"hypixel.net", "hypixel.io"}) {
            if (host.equals(blocked) || host.endsWith("." + blocked)) return false;
        }
        return true;
    }
}
