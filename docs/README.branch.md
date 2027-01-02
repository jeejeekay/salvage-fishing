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

### Lava

Salvage Fishing has no pool for plain lava: a rod has to be able to fish lava first. It ships pools for the lava
bobbers of **Nether Depths Upgrade** and **Aquaculture 2** (with a lava hook, such as the ones the Lava Fishing
add-on adds), using each mod's own lava and Nether tables; a mod or pack adds any other (below). In lava the dive
plays differently from water:

- **The channel is wide.** The walls stay back, and **big rocks stand in the lava** instead: each takes up a third to a half of the channel and has to be worked round.
- **Most rocks drift**: about three in five slide from side to side, turning back when they touch a wall. The
  rest stand still.
- **Ledges come in pairs**: one juts out from one wall to about the middle, the next a little lower from the
  other wall, so the hook has to go round one tip and back round the other. Every lava dive has at least one pair.
- **Fish swim big patterns** as wide as the lava allows: triangles, meandering loops, laps round a rock that
  stands still, and **zig-zags that run from one edge of the lava to the other**, so there is no slipping past
  one along a wall. **The lava flows round each pattern with its fish**, shown as a glowing band with flecks
  running the way it goes, strongest in the fish's wake. Nothing swims between the two ledges of a pair, or where
  a rock drifts.
- **The currents are gentle.** They nudge the hook along, sideways or down, but drifting beats them, and one going
  up only slows the hook: **it still sinks by itself** and is never held still.
- **Everything that isn't a fish** rests on a ledge, or on top of a still rock that has no fish circling it.
- Catches go by the same rules as water (deeper is better; Lure means more fish).

### Void

A pool with the `void` theme is a different game: an open starfield under the void's "surface", the camera on the
hook. Salvage Fishing ships one for **Ore Fish Farm's** bobber hanging over the void, with Ore Fish Farm's void tables.

- **The hook always flies forward**, much faster than in water, and **draws its line behind it**: the line shows
  where it has been, back to where it went in. A and D turn it (it keeps its momentum, so it swings
  round rather than snapping); W slows it; a double tap on A or D dashes sideways. Holding the left mouse button turns
  it toward the cursor.
- **The line runs out as you fly** (the bar on the right; dashing uses it faster), and then the dive ends with
  nothing. So does flying back up into the surface, or hitting a **meteor**.
- Meteors are drawn from a tile sheet, `assets/salvagefishing/textures/gui/void_meteors.png` (96 x 144: 24 px cells,
  rows = large / medium / small in end stone, then the same in obsidian; column = a different rock), so a resource pack
  can repaint them. The End has end stone ones, every other dimension obsidian.
- **Bottom feeders** (`#salvagefishing:bottom_feeders`) sit still on big floating rocks (**end stone in the End, obsidian in every
  other dimension**) and turn with them: fly round the rock to snag one, without hitting it. A dive only has these rocks when its table has a bottom
  feeder. They are drawn from `textures/gui/void_platforms.png` (144 x 72: 36 px cells, top row end stone, bottom row
  obsidian, column = a different rock; things sit on the middle of each side, 14 px from the cell's centre).
- Other things that aren't fish **drift and spin**. **Fish have to be chased**: some dart off, some bolt when the hook comes
  close and then tire, some circle, some skitter, some streak across. Each leaves a glowing trail that **drags the
  hook** the way the fish went.

## For modpacks and mod authors

Everything is data-driven; no code is needed to add liquids or change what's caught.

### Terrain tile sheets

The rock walls, the rocks standing in the shaft and the floor are put together from 4 x 4 pixel tiles in
`assets/salvagefishing/textures/gui/terrain_water.png` and `terrain_lava.png` (64 x 20: 16 columns x 5 rows), so a
resource pack can repaint the terrain. Larger sheets with the same layout work too.

- **Rows 0 and 1**: rock that touches open water or lava, two versions of each tile. The **column says which sides
  are open**: add 1 if open above, 2 on the right, 4 below, 8 on the left (column 0: no open side; column 3: open
  above and right, an outer corner; column 15: a lone block).
- **Row 2**: the same for a block whose top is a shelf catches rest on (a brighter top); odd columns only.
- **Row 3**: inside the rock: columns 0-7 one block in, 8-15 deep inside (8 versions each).
- **Row 4**: the floor: columns 0-7 its top row, 8-15 under it (8 versions each).

Transparent pixels show the water behind. `tools/preview_terrain.py <sheet> <out.png> [--lava]` (on the `source`
branch) shows a sheet as a dive without the game. The sheets in the mod are the original look, redrawn a little
cleaner (1.16.1).

### Trying a game without fishing

`/salvagefishing test void` opens the void game with a made-up field (vanilla fish and End things); nothing is sent
to the server and nothing is caught for real. When a dive ends the next starts; Esc leaves.

### Dive pools

`data/<namespace>/salvagefishing_pools/<name>.json` decides which liquids start a dive:

```json
{ "fluid": "#minecraft:water", "loot_table": "minecraft:gameplay/fishing", "theme": "water" }
```

| Field | Meaning |
|---|---|
| `fluid` | A fluid id, or a fluid tag starting with `#`. Left out (only together with `hook`): a bobber of that type hanging still in the air over open void (nothing under it for 512 blocks) |
| `loot_table` *(optional)* | The table that fills the shaft. If `<loot_table>/<dimension namespace>/<dimension path>` exists, it is used in that dimension instead. Left out, the pool uses its theme's base table (below) |
| `nether_loot_table` *(optional)* | A second table, used in the Nether in place of `loot_table` (if it exists). The per-dimension rule then applies to whichever was picked |
| `nether` *(optional)* | What counts as the Nether for `nether_loot_table`: `dimension` (default: the dimension `minecraft:the_nether`) or `ceiling` (any dimension with a ceiling) |
| `theme` | `water`, `lava` or `void`: the look, and how the dive plays (see Lava and Void above) |
| `hook` *(optional)* | Only bobbers of this entity type dive here (e.g. a mod's lava bobber) |
| `direct` *(optional)* | `true`: catches go straight to the inventory instead of flying out (for liquids that would burn them) |
| `colors` *(optional)* | Any of `sky, top, mid, bottom, foam, light, deep, bubble` as `"#RRGGBB"` or `"#AARRGGBB"`. A pool that sets `mid`, `bottom` or `light` gets its rock painted in those colours instead of from the terrain tile sheet (below) |
| `floor_loot_table` *(optional)* | The floor treasure's table (see below) |

Salvage Fishing ships `salvagefishing:water` (any bobber, vanilla's fishing table), two lava pools for other
mods' bobbers, `salvagefishing:nether_depths_upgrade` and `salvagefishing:aquaculture`, and a void pool for Ore Fish
Farm's, `salvagefishing:ore_fish_farm_void` (its tables `orefishfarm:gameplay/void_fishing`, and that table's
`minecraft/the_end` version in the End); a pool for a bobber type
that isn't installed never matches anything. Rock is always drawn as a dark silhouette, so any liquid can have its
own look with just colours.

A dive starts once the bobber is **floating** in a pool's liquid: it has stopped falling there, and is not lying
on the bottom. A bobber that sinks through a liquid it can't fish (a plain rod cast into lava, a lava-only bobber
cast into water) starts nothing.

### Base tables

A pool that names no `loot_table` uses its theme's base table: `minecraft:gameplay/fishing` for `water`, and
`salvagefishing:fishing/lava` for `lava`, which is cooked cod and cooked salmon (weights 60 and 25, as cod and salmon
have in vanilla). The smallest lava pool is therefore:

```json
{ "fluid": "#minecraft:lava", "theme": "lava", "direct": true }
```

To change what every such lava pool gives, override `data/salvagefishing/@LOOT_DIR@/fishing/lava.json` in your pack.

`salvagefishing:fishing/void` also exists but is empty: a placeholder for a void theme that isn't built yet.
A pool applies to the player's fishing bobber once it floats in the pool's liquid: vanilla's bobber, or a mod's own
(a lava bobber, say) as long as it is a normal fishing bobber, built on vanilla's. `hook` limits a pool to one
bobber type. What is caught always comes from the pool's table, not from the other mod's own fishing code, so point
`loot_table` at that mod's lava table if it has one.

### Floor treasure

The floor item is rolled from the pool's `floor_loot_table` if it has one, otherwise from
`<pool namespace>:floor/<pool name>` if a pack adds it, otherwise from `<pool namespace>:floor/<pool name>_default`.
An empty roll means no floor treasure. The default, `salvagefishing:floor/water_default`, is one roll of
`minecraft:gameplay/fishing/treasure` (enchanted books, bows, rods, name tags, saddles, nautilus shells).

To change the water floor, add `data/salvagefishing/@LOOT_DIR@/floor/water.json` in your pack or mod. The mod's
own table is `floor/water_default`, so yours wins without overriding anything and load order doesn't matter.

### Tags

- `#salvagefishing:bottom_feeders`: fish that rest in coves (water), on rocks (lava), or ride floating rocks (void).
- `#salvagefishing:fast_swimmers`: fish that swim fast laps.

### Loot modifiers and events

When a catch is given, it goes through global loot modifiers once more under the table id
`salvagefishing:catch`, with the real bobber and player, so modifiers that act on the player still work.
`ItemFishedEvent` is fired just as for normal fishing. If a mod cancels it (Nether Depths Upgrade does, to hand its
fish out as live mobs), Salvage Fishing gives nothing itself but the rod still wears by what the event asks, as in
vanilla.

### Rods, luck and lure

- **Luck** (what the table is rolled with) is the higher of the rod's Luck of the Sea and the luck the bobber was
  cast with, plus the player's own luck. A mod's rod can add to the bobber's luck (an Aquaculture gold or glowstone
  hook adds 1); taking the higher of the two means the enchantment is never counted twice.
- **Lure** (how many fish a dive has) works the same way: Aquaculture's bait and Neptunium rods add to it (up to 5).
- **Rod wear**: after a catch the rod reels in through its own code, so each rod wears the way it normally does.
  Aquaculture's rods never break (a worn-out one keeps its hook, bait, line and bobber) and its iron, diamond and
  nether star hooks can save the wear. A rod whose code doesn't reel in is worn the vanilla way.
- **Aquaculture's bait** is used up per catch, as with its own fishing.

## Licence

MIT for the code, All Rights Reserved for everything else (textures, models, texts, data and names). See [LICENSE](LICENSE).
