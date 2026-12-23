# BloodRush

A client-side Fabric mod that helps with blood rushing in SkyBlock-style dungeons: getting to the Blood Room as fast as possible.

> [!WARNING]
> **Using this mod may break Hypixel's rules and can get your account banned.**
> It shows things you normally could not see, such as mobs and doors behind walls and the way through rooms nobody has opened yet.
> **The mod does not turn itself off on Hypixel.** The code contains a server check, but it is not in use.
> It was made for SkyBlock dungeons and has been tried on a practice server. Wherever you play, check the server's rules first. You use it at your own risk.

## What it does

- **Blood line:** a red line along a walkable path to the Blood Room, door by door. Orange parts mean no path was found and only show the direction.
- **Key path:** a black line to a dropped key, or to the closest starred (✯) mob in your room while the next door still needs a key.
- **Mob outlines:** a white outline around every starred mob in your room and the next one, also through walls.
- **Key alert:** big text and a sound when your team gets a Wither Key or Blood Key.
- **Door highlight:** a box around every Wither and Blood Door, also through walls. Red while locked, green once your team has the key.
- **Dungeon waypoints:** boxes you place in a room, saved per room and turned with it, so they show up in the same spot in every run. Works like [Odin](https://github.com/odtheking/Odin)'s Dungeon Waypoints, and packs can be shared with Odin both ways. Secret waypoints hide once you take the secret (chest, lever, essence, item or bat), and etherwarp waypoints hide once you warp to them.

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

### Dungeon waypoints

Turn on **Edit waypoints** in the settings (or bind a key to *Toggle waypoint editing*). Then, inside a room:

- **Right click** a block to add a waypoint, or to remove the one that is there. Aiming at air puts it 5 blocks in front of you.
- **Sneak + right click** gives a waypoint a title, if **Waypoint titles** is on.
- *Cycle waypoint type* (a key you bind) steps through None, Normal, Secret and Etherwarp, each with its own colour.

| | |
|---|---|
| `/dwp` | Choose which packs show and which one you edit |
| `/dwp type none\|normal\|secret\|etherwarp` | Type of the next waypoint |
| `/dwp color RRGGBBAA` | Colour of the next waypoint |
| `/dwp fill` | Filled box or outline |
| `/dwp depth` | Hidden behind blocks, or seen through walls |
| `/dwp useblocksize` | Box the size of the block, or the size below |
| `/dwp size x y z` | Box size from 0.1 to 1.0 |
| `/dwp resetsecrets` | Show used secret waypoints again |
| `/dwp export` | Copy the edited pack to the clipboard, in Odin's format |
| `/dwp import [text or https link]` | Add a pack from an Odin string or JSON, or from the clipboard |

Packs are saved in `config/bloodrush/dungeon-waypoints`, one JSON file per pack. `/dungeonwaypoints` is the same command as `/dwp`.

## Build

With JDK 25:

```
./gradlew build -Pmc=26.2
./gradlew build -Pmc=26.3
```

The jars are written to `build/libs`.

## Known limits

- The outlines, door highlight and waypoints were tested in a small test dungeon, not yet on a real server.
- Waypoints only work in rooms from Odin's room list, and need the room's roof to be loaded.
- Not tested with shaders or Sodium.
- The route only covers parts of the dungeon that your game has loaded.

## Credits

- [NoammAddons](https://github.com/Noamm9/NoammAddons) (CC0): dungeon grid constants, door blocks and how name tags belong to mobs.
- [Odin](https://github.com/odtheking/Odin) (BSD 3-Clause, Copyright (c) 2025, odtheking): Dungeon Waypoints, Door Highlight, room recognition and `rooms.json` are ported from it. See [LICENSE-Odin.txt](LICENSE-Odin.txt).
- `rooms.csv` is based on the room table of the Hypixel SkyBlock Wiki (hypixelskyblock.minecraft.wiki). The mod itself does not use it.

Not affiliated with or endorsed by Hypixel, Mojang or Microsoft.
