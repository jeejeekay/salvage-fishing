# Salvage Fishing

A Minecraft mod that turns fishing into a dive. Cast into water and, once the bobber settles, the hook drops
down a 2D shaft between rock walls. Steer it past the rock and snag what you want on the way down. Inspired by the
salvage minigame in *The Legend of Zelda: Phantom Hourglass*.

**This branch is the @LOADER_NAME@ version for Minecraft @MC@** (the mod is the same on every version; other
versions are on the other `mc/...` branches). Needs only @LOADER_NAME@, no other mods. Install on both the client and
the server.

## Playing

| Action | Keys | Mouse |
|---|---|---|
| Drift sideways | Hold A / D (or the arrow keys) | Hold the left button with the cursor near the hook |
| Jig (a quick sideways jerk) | Double-tap A / D; while the jig is live (0.75 s), each single tap jigs again | Hold the left button further from the hook |
| Sink slower | Hold W (or the up arrow) | Drag up above the hook |
| Reel in | Right-click or Esc | |

- **Touch something to catch it.** It rides a wave up to you and is given like a normal fishing catch (XP, the
  "fish caught" stat, the fishing advancement, one point of rod wear).
- **Hitting rock** ends the dive with nothing.
- **It gets darker the deeper you go**, with a little light around the hook. A depth gauge shows how far down you are.

### What's down there

Everything in the shaft comes from the water's normal fishing loot table, including anything other mods or
datapacks add to it.

- **Fish** (anything in `#minecraft:fishes`) swim back and forth in open water. Fish in
  `#salvagefishing:fast_swimmers` swim fast laps instead, and fish in `#salvagefishing:bottom_feeders` rest at the
  back of coves cut into the rock, where you have to jig the hook in to reach them.
- **Everything else** (junk and treasure) rests on rock shelves jutting from the walls.
- **The floor** holds one more item, rolled once from its own table (by default one roll of vanilla fishing treasure).
- **Deeper is better:** rarer items turn up more often the further down you go. An item with weight *w* at
  depth fraction *d* counts as *w*^(1 − 1.6·*d*).
- **Lure** packs the swimming fish closer together, so a Lure III rod meets about twice as many fish.

## For modpacks and mod authors

Everything is data-driven; no code is needed to add liquids or change what's caught.

### Dive pools

`data/<namespace>/salvagefishing_pools/<name>.json` decides which liquids start a dive:

```json
{ "fluid": "#minecraft:water", "loot_table": "minecraft:gameplay/fishing", "theme": "water" }
```

| Field | Meaning |
|---|---|
| `fluid` | A fluid id, or a fluid tag starting with `#` |
| `loot_table` | The table that fills the shaft. If `<loot_table>/<dimension namespace>/<dimension path>` exists, it is used in that dimension instead |
| `theme` | `water` or `lava` |
| `hook` *(optional)* | Only bobbers of this entity type dive here (e.g. a mod's lava bobber) |
| `direct` *(optional)* | `true`: catches go straight to the inventory instead of flying out (for liquids that would burn them) |
| `colors` *(optional)* | Any of `sky, top, mid, bottom, foam, light, deep, bubble` as `"#RRGGBB"` or `"#AARRGGBB"` |
| `floor_loot_table` *(optional)* | The floor treasure's table (see below) |

Salvage Fishing ships one pool, `salvagefishing:water`. Rock is always drawn as a dark silhouette, so any liquid
can have its own look with just colours.

### Floor treasure

The floor item is rolled from the pool's `floor_loot_table` if it has one, otherwise from
`<pool namespace>:floor/<pool name>` if a pack adds it, otherwise from `<pool namespace>:floor/<pool name>_default`.
An empty roll means no floor treasure. The default, `salvagefishing:floor/water_default`, is one roll of
`minecraft:gameplay/fishing/treasure` (enchanted books, bows, rods, name tags, saddles, nautilus shells).

To change the water floor, add `data/salvagefishing/@LOOT_DIR@/floor/water.json` in your pack or mod. The mod's
own table is `floor/water_default`, so yours wins without overriding anything and load order doesn't matter.

### Tags

- `#salvagefishing:bottom_feeders`: fish that rest in coves.
- `#salvagefishing:fast_swimmers`: fish that swim fast laps.

### Loot modifiers and events

When a catch is given, it goes through global loot modifiers once more under the table id
`salvagefishing:catch`, with the real bobber and player, so modifiers that act on the player still work.
`ItemFishedEvent` is fired just as for normal fishing.

## Licence

MIT. See [LICENSE](LICENSE).
