# Salvage Fishing: changes

## 1.16.1

- The rock tiles are back to the original look, redrawn a little cleaner: flat dark stone with a thin lit rim,
  no blur. (The softened sheets of 1.16.0 are gone.)
- Every version is now built with its own Minecraft version's Java (17, 21 or 25). Nothing changes for players:
  each jar already needed only the Java its Minecraft version uses.

## 1.16.0

The first version built for every loader: Forge (1.20.1), NeoForge (1.20.4 to 26.3) and Fabric (1.20 to 26.3).
Every version now has everything 1.20.1 had been getting on its own since 1.12.

**Lava**
- Zig-zag fish swim from one edge of the lava to the other, so there is no slipping past one along a wall.
- Ledges, in pairs: one from each wall, the second just under the first one's tip. The hook has to go round one
  tip and back round the other.
- About three rocks in five drift from side to side and turn back when they touch a wall.
- Nothing swims between the two ledges of a pair, or where a rock drifts.

**Every version (new outside 1.20.1)**
- Void dives: a second game for pools with the `void` theme. Steer the hook freely, chase the fish, keep clear
  of the meteors and the surface, before the line runs out.
- Lava dives with the gentle currents, big fish patterns and laps round a rock.
- Rock and floor drawn from tile sheets a resource pack can replace.
- After a catch the rod reels itself in through its own code, so other mods' rods behave as they do in normal
  fishing.
- Luck and Lure also count what the bobber was cast with (a mod's hooks and bait), on top of the rod's
  enchantments and the player's luck.
- Pools for the lava bobbers of Nether Depths Upgrade and Aquaculture 2, using those mods' own lava and Nether
  tables. Aquaculture hooks change the dive (weight, bite window, double catch, catch sound, line colour) and
  its bait is used up, where Aquaculture exists for the Minecraft version (NeoForge 1.20.4, 1.21.1, 1.21.11,
  26.1, 26.2).
- `/salvagefishing test void` opens a made-up void dive without fishing.

**Fabric**
- Needs Fabric API. A player whose game doesn't have the mod can still join and fishes as usual.
- Fabric has no loot modifiers and no "item fished" event, so mods that change catches that way have nothing
  to hook into there; catches come straight from the pool's loot table.

Clients and servers need the same version of the mod (the layout of a lava dive changed).

## Before 1.16.0 (not released)

- 1.15.0: terrain from tile sheets; the void line follows the hook's eye.
- 1.14.0: gentle lava currents; the void hook draws its line behind it; meteors from a tile sheet.
- 1.13.0: void dives.
- 1.12.x: pools can use another mod's tables and a Nether table; other mods' hooks, luck, lure and bait count;
  bigger lava fish patterns.
- 1.11.x: lava dives.
- 1.10.0: every Minecraft version from 1.20.1 to 26.3; the fishing line is a smooth curve.
