# BloodRush

A client-side Fabric mod that helps with blood rushing in SkyBlock-style dungeons: getting to the Blood Room as fast as possible.

> [!WARNING]
> **Using this mod may break Hypixel's rules and can get your account banned.**
> It shows things you normally could not see, such as mobs behind walls and the way through rooms nobody has opened yet.
> **The mod does not turn itself off on Hypixel.** The code contains a server check, but it is not in use.
> It was made for SkyBlock dungeons and has been tried on a practice server. Wherever you play, check the server's rules first. You use it at your own risk.

## What it does

- **Blood line:** a red line along a walkable path to the Blood Room, door by door. Orange parts mean no path was found and only show the direction.
- **Key path:** a black line to a dropped key, or to the closest starred (✯) mob in your room while the next door still needs a key.
- **Mob outlines:** a white outline around every starred mob in your room and the next one, also through walls.
- **Key alert:** big text and a sound when your team gets a Wither Key or Blood Key.

Everything can be switched on or off separately. The mod only draws and plays sounds: it does not move, aim or click for you.

## How it works

The mod reads the blocks and mobs the server has already sent to your game. From those it finds the rooms and doors, works out the route to the Blood Door and searches for a path you can walk. It does not send anything to the server or anywhere else.

## Install

You need:

- Minecraft **26.2** or **26.3**
- [Fabric Loader](https://fabricmc.net/use/) 0.19.5 or newer
- [Fabric API](https://modrinth.com/mod/fabric-api)
- Java 25

Build the jar for your Minecraft version (see below) and put it in your `mods` folder. Remove any older version of the mod.

## Controls

| | |
|---|---|
| `K` or `/bloodrush` | Open the settings |
| `/bloodrush key` | Turn the key path on or off |
| `/bloodrush rescan` | Scan the dungeon again |
| `/bloodrush status` | Show what the mod sees right now |

## Build

With JDK 25:

```
./gradlew build -Pmc=26.2
./gradlew build -Pmc=26.3
```

The jars are written to `build/libs`.

## Known limits

- The outlines were tested in a small test dungeon, not yet on a real server.
- Not tested with shaders or Sodium.
- The route only covers parts of the dungeon that your game has loaded.

## Credits

- [NoammAddons](https://github.com/Noamm9/NoammAddons) (CC0): dungeon grid constants, door blocks and how name tags belong to mobs.
- `rooms.csv` is based on the room table of the Hypixel SkyBlock Wiki (hypixelskyblock.minecraft.wiki). The mod itself does not use it.

Not affiliated with or endorsed by Hypixel, Mojang or Microsoft.
