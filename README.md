# Salvage Fishing: source for every Minecraft version

This branch is where the mod is written. The `mc/<version>` branches (one per Minecraft version, the ones the
jars are built from) are **generated** from it; don't edit those by hand.

    common/java, common/resources     the mod itself: identical on every Minecraft version
    layers/<layer>/java|resources     the small parts that follow a Minecraft version or loader
    test/common, test/<layer>         build-only checks (become src/selftest; never in a jar)
    build/, wrapper/, ci/             Gradle files, Gradle wrappers, the GitHub workflow and its scripts
    docs/                             README templates for the generated branches
    versions.json                     for each Minecraft version: loader, tool versions, which layers; and the
                                      same for its Fabric project ("fabric")
    tools/gen.py                      puts one version's branch together (its forge/ or neoforge/ project, and fabric/)
    tools/publish.sh                  gen.py + commit + push to a branch
    tools/release_manifest.py         writes release/manifest.json and release/UPLOAD-LIST.md: every jar of a
                                      release with its loader and Minecraft versions
    tools/collect_jars.sh             fetches the jars GitHub built and tested (from the ci-out branches)
    CHANGELOG.md                      release notes (copied onto every branch)

## How the code is split

`common/` never names a class that Minecraft or the loaders renamed or reshaped. Everything like that goes
through a handful of small classes that each layer provides:

| Class | What it hides |
|---|---|
| `SalvageFishing` (+ `client/SalvageFishingClient` from 1.21.6) | the loader's mod entry point and events |
| `Platform` | loot tables, loot parameters, loot modifiers, the "item fished" event, enchantments, registries, rod wear |
| `Ids` | making an id from `"namespace:path"` |
| `net/Net` (+ `client/ClientNet` from 1.21.6) | the three network messages |
| `client/DiveScreen` | the game's screen class: key and mouse input, the frame callback |
| `client/Gfx` | drawing: fills, the painted textures, items, text, clipping, transforms |
| `client/Baked` | a texture painted in code |

A version's `layers` list in `versions.json` is applied in order; a later layer's file replaces an earlier
layer's file of the same name. So `neo-base` is the whole NeoForge 1.20.4 set and each later layer only holds
the files that had to change at that Minecraft version. `replace` holds plain renames (for example
`ResourceLocation` became `Identifier` in 1.21.11) so they don't need a copy of every file.

## Fabric

Every branch has two projects: `forge/` or `neoforge/`, and `fabric/`. The Fabric project takes the same layers
for everything that is plain Minecraft (screens, drawing, ids), then the `fabric-*` layers, which come last and
hold every loader-specific class (`SalvageFishing`, `Platform`, `net/Net`, `client/ClientNet`,
`client/SalvageFishingClient`, `client/TestCommand`), so nothing of the other loader's is left. The Fabric
build uses Mojang's names like the rest (Loom's official mappings; from 26.1 the game isn't obfuscated).
Differences that matter in play: no loot modifiers and no "item fished" event (catches come straight from the
table), no Aquaculture, and the network messages carry the network version in their names because Fabric has
no version check (a player without the mod, or with another version, just fishes as usual).

## Changing the mod

1. Edit `common/` (and a layer, if the change needs something new from the game).
2. `tools/publish.sh <version> wip/<version> "message"` pushes a trial branch; GitHub builds it, starts a
   dedicated server with it and runs `SelfTest`, then starts a client and photographs a scripted dive. The
   results land on the branch `ci-out/wip-<version>`.
3. When it is right: `tools/publish.sh <version> mc/<version> "message"` for every version, and bump
   `mod_version` in `versions.json` first. Push the branches one at a time (GitHub starts no builds when many
   branches arrive at once).

## Releasing

`python3 tools/release_manifest.py` lists the release's jars (`release/UPLOAD-LIST.md`, `release/manifest.json`).
`tools/collect_jars.sh <folder>` fetches the jars GitHub built from the `mc/*` branches, after checking that
each one's build, self-test and screenshot run passed for the branch's newest commit. Nothing uploads by itself.

## Adding a Minecraft version

Add it to `versions.json` with the previous version's layers, publish to `wip/<version>` and read the compiler
errors on `ci-out`. `tools/publish.sh ... --probe <file>` adds a list of game classes whose signatures the build
prints (`ci/scripts/probe.sh`), which is how to see what a class looks like in that version. A real change gets a
new layer with just the changed files; a rename gets a `replace` entry.
