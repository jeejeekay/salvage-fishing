# Building (Minecraft @MC@, @LOADER_NAME@)

This branch is **generated**: its files are put together from the `source` branch of this repository
(`tools/gen.py`, see `README.md` there). Change the mod on `source` and regenerate, or the next regeneration
overwrites edits made here.

- `@LOADER@/` is a normal Gradle project. `gradlew build` makes `@LOADER@/build/libs/salvagefishing-@LOADER@-mc@MC@-<version>.jar`.
- `@LOADER@/src/main/java/IGoByJake/salvagefishing/`
  - `DiveCourse`, `DiveLava`, `DivePath`, `DivePools`, `DiveServer`, `DiveStart`, `SampleHook`, `client/Dive`: the mod. Identical on every Minecraft version.
  - `SalvageFishing`, `Platform`, `net/Net`, `client/DiveScreen`, `client/Gfx`, `client/Baked`, `client/ClientDive`:
    the small parts that follow this Minecraft version and loader (events, loot and registry lookups, network,
    screen input, drawing).
- `@LOADER@/src/selftest/` is only used by the build's tests and is never in the jar:
  - `gradlew runSelftestServer` starts a dedicated server, runs the checks in `SelfTest` and stops
    (report: `@LOADER@/run/selftest/selftest.txt`).
  - `gradlew runDemoClient` starts a client that plays a scripted dive on the title screen, for screenshots.
- GitHub builds and tests every push (`.github/workflows/build.yml`), one job per loader project; the logs, the
  self-test report, the screenshots and the finished jar land on the branch `ci-out/mc-@MC@` (the Fabric
  project's on `ci-out/mc-@MC@-fabric`).@FABRIC_NOTE@
