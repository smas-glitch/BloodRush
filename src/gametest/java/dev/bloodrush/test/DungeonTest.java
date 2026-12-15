package dev.bloodrush.test;

import dev.bloodrush.client.BloodRushClient;
import com.mojang.blaze3d.platform.InputConstants;
import dev.bloodrush.core.DungeonGrid;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Same layout as CoreCheck: entrance 0, 1x2 room 1+2, Wither Door to 8, Blood Door to 14, side room 6. */
public class DungeonTest implements FabricClientGameTest {
    private TestServerContext server;

    @Override
    public void runTest(ClientGameTestContext context) {
        context.runOnClient(mc -> mc.options.renderDistance().set(12));
        try (TestSingleplayerContext game = context.worldBuilder().create()) {
            server = game.getServer();
            server.runCommand("gamemode creative @a");
            server.runCommand("effect give @a night_vision infinite 0 true");
            server.runCommand("forceload add -210 -210 -100 -90");
            server.runCommand("tp @a -185 110 -185");
            context.waitTicks(60);

            for (int cell : new int[]{0, 1, 2, 6, 8, 14}) room(cell);
            door(0, 1, "infested_chiseled_stone_bricks");
            door(0, 6, null);
            join(1, 2);
            door(2, 8, "coal_block");
            door(8, 14, "red_terracotta");
            // Wall with one opening in the 1x2 room.
            int x2 = DungeonGrid.centerX(2), z2 = DungeonGrid.centerZ(2);
            fill(x2 - 14, 69, z2 + 5, x2 + 10, 76, z2 + 5, "blue_concrete");

            server.runCommand("tp @a -184.5 69 -184.5 -90 15");
            context.waitTicks(60);
            show(context, "1-entrance", "ROUTING", "0 outlined");

            server.runCommand("tp @a " + (DungeonGrid.centerX(1) + 8) + " 69 " + (z2 - 6) + " -65 15");
            context.waitTicks(20);
            show(context, "2-wall-room", "ROUTING", "2 doors");

            mob("first", x2 - 8, z2 - 2, "✯ Crypt Lurker 10M❤");
            mob("second", x2 + 6, z2 + 11, "✯ Zombie Grunt 24,000❤"); // behind the wall
            mob("third", x2 - 4, z2 - 8, "✯ Lost Adventurer 52,000❤");
            mob("plain", x2 - 10, z2 - 10, "Angry Archaeologist 12,000❤"); // no star, so no outline
            context.waitTicks(20);
            show(context, "2b-all-mobs", "key path to MOB (3 seen)", "3 outlined");
            server.runCommand("kill @e[tag=first]");
            context.waitTicks(40);
            show(context, "2c-one-killed", "key path to MOB (2 seen)", "2 outlined");
            context.runOnClient(mc -> BloodRushClient.setThroughWalls(false));
            context.waitTicks(10);
            show(context, "2c-walls-hide", "(2 seen)", "1 outlined");
            context.runOnClient(mc -> BloodRushClient.setThroughWalls(true));
            server.runCommand("kill @e[tag=second]");
            server.runCommand("kill @e[tag=third]");
            server.runCommand("kill @e[tag=plain]");
            context.waitTicks(30);
            server.runCommand("summon armor_stand " + (x2 - 8) + " 69 " + (z2 - 2) + " {NoGravity:1b,Tags:[\"key\"],CustomName:\"Wither Key\"}");
            context.waitTicks(40);
            show(context, "2d-key", "key path to KEY (1 seen)", "0 outlined");
            server.runCommand("tp @a " + (x2 - 10) + " 69 " + (z2 - 2));
            context.waitTicks(20);
            server.runCommand("kill @e[tag=key]");
            context.waitTicks(12);
            show(context, "2e-alert", "keys 1 wither", "");
            context.waitTicks(28);
            show(context, "2e-key-taken", "key path to nothing", "keys 1 wither");
            int doorZ = (z2 + DungeonGrid.centerZ(8)) / 2;
            fill(x2 - 1, 69, doorZ - 1, x2 + 1, 72, doorZ + 1, "air");
            context.waitTicks(20);
            show(context, "2f-door-open", "next locked door BLOOD", "keys 0 wither");

            server.runCommand("tp @a " + DungeonGrid.centerX(8) + " 69 " + DungeonGrid.centerZ(8) + " 0 10");
            context.waitTicks(20);
            show(context, "3-before-blood", "ROUTING", "1 doors");

            server.runCommand("tp @a " + DungeonGrid.centerX(14) + " 69 " + DungeonGrid.centerZ(14));
            context.waitTicks(20);
            show(context, "4-blood", "ARRIVED", "");

            context.getInput().pressKey(InputConstants.KEY_K);
            context.waitTicks(5);
            show(context, "5-settings", "", "");
            if (context.computeOnClient(mc -> mc.gui.screen() == null)) throw new AssertionError("settings screen did not open");
        }
    }

    private static void show(ClientGameTestContext context, String name, String state, String route) {
        String status = context.computeOnClient(mc -> BloodRushClient.status());
        Path picture = context.takeScreenshot(name);
        System.out.println("BLOODRUSH " + name + ": " + status + " -> " + picture);
        if (name.startsWith("2b") || name.startsWith("2c")) {
            check(picture, "mob outlines", 0xFFFFFF);
        }
        if (!status.contains(state) || !status.contains(route) || status.contains("without a path")) {
            throw new AssertionError(name + ": expected " + state + " " + route + ", got: " + status);
        }
    }

    /** Looks for a colour in the upper part of the picture, away from the hotbar and chat. */
    private static void check(Path picture, String what, int rgb) {
        try {
            BufferedImage image = ImageIO.read(picture.toFile());
            int count = 0;
            for (int x = 0; x < image.getWidth() * 4 / 5; x++) for (int y = image.getHeight() / 4; y < image.getHeight() * 3 / 4; y++) {
                int seen = image.getRGB(x, y);
                boolean same = true;
                for (int shift = 0; shift <= 16; shift += 8) same &= Math.abs((seen >> shift & 255) - (rgb >> shift & 255)) <= 40;
                if (same) count++;
            }
            System.out.println("BLOODRUSH   " + what + ": " + count + " pixels");
            if (count < 30) throw new AssertionError(what + " is not visible in " + picture);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    /** A mob with its name tag as a separate armor stand above it, like on the server. */
    private void mob(String tag, int x, int z, String name) {
        server.runCommand("summon husk " + x + " 69 " + z + " {NoAI:1b,Silent:1b,Tags:[\"" + tag + "\"]}");
        server.runCommand("summon armor_stand " + x + " 71 " + z + " {NoGravity:1b,Invisible:1b,Marker:1b,Tags:[\"" + tag + "\"],CustomName:\"" + name + "\"}");
    }

    private void room(int cell) {
        int x = DungeonGrid.centerX(cell), z = DungeonGrid.centerZ(cell);
        fill(x - 15, 68, z - 15, x + 15, 90, z + 15, "stone_bricks");
        fill(x - 14, 69, z - 14, x + 14, 89, z + 14, "air");
        fill(x - 14, 90, z - 14, x + 14, 90, z + 14, "glass");
    }

    private void door(int a, int b, String block) {
        int x = (DungeonGrid.centerX(a) + DungeonGrid.centerX(b)) / 2, z = (DungeonGrid.centerZ(a) + DungeonGrid.centerZ(b)) / 2;
        boolean alongX = b == a + 1;
        int rx = alongX ? 2 : 1, rz = alongX ? 1 : 2;
        fill(x - rx, 68, z - rz, x + rx, 73, z + rz, "stone_bricks");
        fill(x - rx, 69, z - rz, x + rx, 72, z + rz, "air");
        if ("infested_chiseled_stone_bricks".equals(block)) fill(x, 69, z, x, 69, z, block);
        else if (block != null) fill(x - 1, 69, z - 1, x + 1, 72, z + 1, block);
    }

    private void join(int a, int b) {
        int x = (DungeonGrid.centerX(a) + DungeonGrid.centerX(b)) / 2, z = DungeonGrid.centerZ(a);
        fill(x - 1, 68, z - 14, x + 1, 68, z + 14, "stone_bricks");
        fill(x - 1, 69, z - 14, x + 1, 89, z + 14, "air");
        fill(x - 1, 90, z - 14, x + 1, 90, z + 14, "glass");
    }

    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
        server.runCommand("fill " + x1 + " " + y1 + " " + z1 + " " + x2 + " " + y2 + " " + z2 + " " + block);
    }
}
