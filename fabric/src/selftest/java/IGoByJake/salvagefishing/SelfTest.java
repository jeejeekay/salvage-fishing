package IGoByJake.salvagefishing;

import IGoByJake.salvagefishing.net.NetTest;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Checks run on a real dedicated server by the build (never part of the released jar): start the server with
 * {@code -Dsalvagefishing.selftest=true} and it loads the mod, runs these, writes {@code selftest.txt} and stops.
 * They catch what a version port breaks without a compile error: data folders that were renamed, loot table
 * formats, loot and enchantment lookups, the network encoding.
 */
public final class SelfTest {
    private static final List<String> LINES = new ArrayList<>();
    private static boolean failed;

    private SelfTest() {
    }

    public static boolean wanted() {
        return System.getProperty("salvagefishing.selftest") != null;
    }

    private static void check(String what, boolean ok, String detail) {
        LINES.add((ok ? "PASS " : "FAIL ") + what + (detail.isEmpty() ? "" : " (" + detail + ")"));
        if (!ok) failed = true;
    }

    /** {@code angler} is a stand-in player from the loader. */
    public static void run(MinecraftServer server, ServerPlayer angler) {
        try {
            checks(server, angler);
        } catch (Throwable t) {
            java.io.StringWriter w = new java.io.StringWriter();
            t.printStackTrace(new java.io.PrintWriter(w));
            check("no exception", false, w.toString());
        }
        LINES.add(failed ? "RESULT FAIL" : "RESULT PASS");
        try {
            Files.write(Path.of("selftest.txt"), LINES);
        } catch (java.io.IOException e) {
            e.printStackTrace();
        }
        LINES.forEach(l -> System.out.println("[selftest] " + l));
        server.halt(false);
    }

    /**
     * Builds a block of liquid in the air near the stand-in player (nothing in the world ticks while this runs, so
     * it doesn't flow), drops vanilla bobbers into it by ticking them by hand, and asks {@link DiveServer.Settle}
     * what it makes of each. The blocks are put back afterwards.
     */
    private static void floatTest(ServerLevel level, ServerPlayer angler) {
        // near the top of the world, in the chunk at 0, 0 (loaded here if it isn't)
        level.getChunk(0, 0);
        int top = level.dimensionType().minY() + level.dimensionType().height();
        net.minecraft.core.BlockPos base = new net.minecraft.core.BlockPos(4, top - 12, 4);
        ItemStack held = angler.getMainHandItem();
        Vec3 was = angler.position();
        angler.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.FISHING_ROD));
        angler.setPos(base.getX() + 1.5, base.getY() + 4, base.getZ() + 1.5);
        double[][] drops = {{0, -0.05, 0}, {0, -0.4, 0}, {0, -1.2, 0}, {0.3, -0.15, 0.1}, {0.05, -0.7, -0.05}};
        try {
            for (boolean lava : new boolean[]{false, true}) {
                net.minecraft.world.level.block.state.BlockState liquid = (lava ? net.minecraft.world.level.block.Blocks.LAVA : net.minecraft.world.level.block.Blocks.WATER).defaultBlockState();
                for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 3; z++) level.setBlock(base.offset(x, y, z), liquid, 2);
                int slowest = 0, never = 0, wrongly = 0;
                for (double[] d : drops) {
                    FishingHook bobber = TestKit.cast(angler, level, 0, 0);
                    bobber.setPos(base.getX() + 1.5, base.getY() + 3.6, base.getZ() + 1.5);
                    bobber.setDeltaMovement(d[0], d[1], d[2]);
                    DiveServer.Settle settle = new DiveServer.Settle(bobber.getId());
                    int inLiquid = 0, floatedAt = -1;
                    for (int t = 0; t < 80 && floatedAt < 0 && !bobber.isRemoved(); t++) {
                        bobber.tick();
                        if (level.getFluidState(bobber.blockPosition()).isEmpty()) continue;
                        inLiquid++;
                        if (settle.floating(bobber)) floatedAt = inLiquid;
                    }
                    bobber.discard();
                    angler.fishing = null;
                    if (lava) { if (floatedAt >= 0) wrongly++; }
                    else if (floatedAt < 0) never++;
                    else slowest = Math.max(slowest, floatedAt);
                }
                if (lava) check("a vanilla bobber sinking through lava is not taken for floating", wrongly == 0, wrongly + " of " + drops.length + " drops");
                else check("a vanilla bobber in water is seen to float within a second", never == 0 && slowest <= 20, never + " never, slowest " + slowest + " ticks in the water");
            }
        } finally {
            for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 3; z++) level.setBlock(base.offset(x, y, z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
            angler.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, held);
            angler.setPos(was.x, was.y, was.z);
            angler.fishing = null;
        }
    }

    private static void checks(MinecraftServer server, ServerPlayer angler) throws Exception {
        ServerLevel level = server.overworld();
        Vec3 at = new Vec3(0.5, 64, 0.5);
        SampleHook hook = new SampleHook(level, at, true);

        check("pools loaded", !DivePools.all().isEmpty(), DivePools.all().size() + " pool(s)");
        DivePools.Pool pool = DivePools.find(Fluids.WATER.defaultFluidState(), hook);
        check("water has a pool", pool != null, "");
        check("lava has no pool", DivePools.find(Fluids.LAVA.defaultFluidState(), hook) == null, "");
        if (pool == null) return;

        check("pool's loot table exists", DiveServer.tableFor(level, pool.table()) != LootTable.EMPTY, pool.table());
        check("floor default table exists", pool.floorDefault() != null && DiveServer.tableFor(level, pool.floorDefault()) != LootTable.EMPTY, String.valueOf(pool.floorDefault()));
        check("unknown table is empty", DiveServer.tableFor(level, "salvagefishing:no/such/table") == LootTable.EMPTY, "");
        check("bobber id", "minecraft:fishing_bobber".equals(Platform.entityTypeId(hook)), Platform.entityTypeId(hook));
        check("dimension id", "minecraft:overworld".equals(Platform.dimensionId(level)), Platform.dimensionId(level));

        ItemStack rod = new ItemStack(Items.FISHING_ROD);
        check("fishing rod is a rod", Platform.isRod(rod), "");
        check("stick is not a rod", !Platform.isRod(new ItemStack(Items.STICK)), "");

        // Filling a shaft: fish swimming, things on shelves, a floor treasure.
        int withFloor = 0, most = 0;
        DiveStart start = null;
        for (int seed = 1; seed <= 20; seed++) {
            List<DiveServer.Entry> entries = new ArrayList<>();
            DiveStart s = DiveServer.fill(level, seed, rod, hook, pool, 0, 0, seed, entries);
            if (s == null) continue;
            if (start == null) start = s;
            most = Math.max(most, entries.size());
            for (DiveServer.Entry e : entries) if (e.y() == DiveCourse.DEPTH - 12) withFloor++;
        }
        check("shafts fill", start != null && most >= 5, "most catches in a dive: " + most);
        check("floor treasure in every dive", withFloor == 20, withFloor + " of 20");
        if (start == null) return;

        // The start message survives the trip over the network.
        DiveStart back = NetTest.roundTrip(start, server);
        boolean same = back.id() == start.id() && back.seed() == start.seed() && back.theme().equals(start.theme())
                && java.util.Arrays.equals(back.colors(), start.colors()) && back.stacks().size() == start.stacks().size();
        for (int i = 0; same && i < start.stacks().size(); i++) {
            same = ItemStack.matches(back.stacks().get(i), start.stacks().get(i)) && java.util.Arrays.equals(back.pos().get(i), start.pos().get(i));
        }
        check("start message round trip", same, start.stacks().size() + " catches");

        // Lava: no pool of our own, but a base table, and a pool that names no table (as another mod or a pack adds
        // one) uses it. A lava dive is laid out differently: loops for the fish, rocks standing in the channel.
        String lavaTable = DivePools.baseTable("lava");
        check("lava base table exists", DiveServer.tableFor(level, lavaTable) != LootTable.EMPTY, lavaTable);
        String voidTable = DivePools.baseTable("void");
        check("void base table exists (an empty placeholder)", DiveServer.tableFor(level, voidTable) != LootTable.EMPTY, voidTable);
        DivePools.Pool lava = DivePools.parse("selftest", "lava", com.google.gson.JsonParser.parseString("{\"fluid\": \"minecraft:lava\", \"theme\": \"lava\"}"));
        check("a lava pool with no table uses the base table", lava != null && lavaTable.equals(lava.table()), lava == null ? "no pool" : lava.table());
        if (lava != null) {
            int fewest = 99, loops = 0, wrong = 0, blocked = 0;
            DiveStart lavaStart = null;
            for (int seed = 1; seed <= 20; seed++) {
                List<DiveServer.Entry> entries = new ArrayList<>();
                DiveStart s = DiveServer.fill(level, seed, rod, hook, lava, 0, 0, seed, entries);
                if (s == null) continue;
                if (lavaStart == null) lavaStart = s;
                fewest = Math.min(fewest, entries.size());
                DiveCourse course = new DiveCourse(seed, true);
                for (int i = 0; i < s.pos().size(); i++) {
                    net.minecraft.world.item.Item item = s.stacks().get(i).getItem();
                    if (item != Items.COOKED_COD && item != Items.COOKED_SALMON) wrong++;
                    if (!DivePath.loops(s.pos().get(i))) continue;
                    loops++;
                    if (!DiveLava.fits(course, s.pos().get(i))) blocked++;
                }
            }
            check("lava shafts fill from the base table", lavaStart != null && fewest >= 2 && wrong == 0, "fewest catches in a dive: " + fewest + ", not cooked cod or salmon: " + wrong);
            check("lava fish swim loops clear of rock", loops > 0 && blocked == 0, loops + " loops, " + blocked + " through rock");
            // 1.16.0: ledges in pairs from opposite walls, rocks that drift between the walls, zig-zags edge to edge
            int pairs = 0, badPairs = 0, drifting = 0, outside = 0, zigzags = 0, short_ = 0;
            for (int seed = 1; seed <= 60; seed++) {
                DiveCourse course = new DiveCourse(seed, true);
                List<DiveCourse.Ledge> ledges = course.ledges();
                if (ledges.size() < 2 || ledges.size() % 2 != 0) badPairs++;
                for (int i = 0; i + 1 < ledges.size(); i += 2) {
                    pairs++;
                    DiveCourse.Ledge a = ledges.get(i), b = ledges.get(i + 1);
                    // opposite walls, and together they leave no straight way down
                    if (a.side() == b.side() || (a.side() < 0 ? a.x1() < b.x0() : b.x1() < a.x0())) badPairs++;
                }
                for (DiveCourse.Rock rk : course.rocks()) {
                    if (!rk.drifts()) continue;
                    drifting++;
                    float l = course.leftMax(rk.top(), rk.bottom() - 1), r = course.rightMin(rk.top(), rk.bottom() - 1);
                    boolean out = rk.dx(0) != 0, touched = false;
                    for (float t = 0; t < 40; t += 0.05F) {
                        float x = rk.x0() + rk.dx(t);
                        if (x < l - 0.01F || x + rk.x1() - rk.x0() > r + 0.01F) out = true;
                        if (x < l + 1.5F || x + rk.x1() - rk.x0() > r - 1.5F) touched = true;
                    }
                    if (out || !touched) outside++;
                }
                for (float[] p : DiveLava.loops(course, new java.util.Random(seed), 0, new ArrayList<>(), DiveCourse.DEPTH - 75)) {
                    if (p[5] != DivePath.ZIGZAG) continue;
                    zigzags++;
                    float[] b = DivePath.of(p).bounds(), span = DiveLava.span(course, p[1] - Math.abs(p[6]) - DiveLava.FISH_R, p[1] + Math.abs(p[6]) + DiveLava.FISH_R);
                    if (b[0] - span[0] > 9 || span[1] - b[2] > 9) short_++; // the ends are rounded: up to 3 + 5 px short
                }
            }
            check("lava ledges come in pairs from opposite walls, with no straight way down between them", pairs > 0 && badPairs == 0, pairs + " pairs, " + badPairs + " wrong");
            check("drifting lava rocks go from wall to wall and stay between them", drifting > 0 && outside == 0, drifting + " rocks, " + outside + " wrong");
            check("lava zig-zags reach both edges of the open lava", zigzags > 0 && short_ == 0, zigzags + " zig-zags, " + short_ + " short");
            if (lavaStart != null) {
                DiveStart lavaBack = NetTest.roundTrip(lavaStart, server);
                boolean lavaSame = lavaBack.theme().equals("lava") && lavaBack.stacks().size() == lavaStart.stacks().size();
                for (int i = 0; lavaSame && i < lavaStart.stacks().size(); i++) lavaSame = java.util.Arrays.equals(lavaBack.pos().get(i), lavaStart.pos().get(i));
                check("lava start message round trip", lavaSame, lavaStart.stacks().size() + " catches");
            }
        }

        // Nether or not: a pool can name a second table for the Nether, by dimension id or by "has a ceiling".
        // (Stand-ins for another mod's tables: the vanilla table outside the Nether, our lava table inside.)
        ServerLevel nether = server.getLevel(net.minecraft.world.level.Level.NETHER);
        String two = "{\"fluid\": \"minecraft:lava\", \"theme\": \"lava\", \"loot_table\": \"minecraft:gameplay/fishing\", \"nether_loot_table\": \"" + lavaTable + "\"";
        DivePools.Pool byDimension = DivePools.parse("selftest", "a", com.google.gson.JsonParser.parseString(two + "}"));
        DivePools.Pool byCeiling = DivePools.parse("selftest", "b", com.google.gson.JsonParser.parseString(two + ", \"nether\": \"ceiling\"}"));
        DivePools.Pool missing = DivePools.parse("selftest", "c", com.google.gson.JsonParser.parseString("{\"fluid\": \"minecraft:lava\", \"loot_table\": \"minecraft:gameplay/fishing\", \"nether_loot_table\": \"selftest:no/such/table\"}"));
        check("the Overworld uses a pool's main table", "minecraft:gameplay/fishing".equals(DiveServer.tableName(level, byDimension)) && "minecraft:gameplay/fishing".equals(DiveServer.tableName(level, byCeiling)), DiveServer.tableName(level, byDimension));
        if (nether == null) check("the Nether is loaded", false, "");
        else {
            check("the Nether uses a pool's Nether table (by dimension)", lavaTable.equals(DiveServer.tableName(nether, byDimension)), DiveServer.tableName(nether, byDimension));
            check("the Nether uses a pool's Nether table (by ceiling)", lavaTable.equals(DiveServer.tableName(nether, byCeiling)), DiveServer.tableName(nether, byCeiling));
            check("a Nether table that doesn't exist falls back to the main one", "minecraft:gameplay/fishing".equals(DiveServer.tableName(nether, missing)), DiveServer.tableName(nether, missing));
        }
        int forOthers = 0;
        for (DivePools.Pool p : DivePools.all()) if (p.hook() != null && p.netherTable() != null) forOthers++;
        check("pools for other mods' lava bobbers are loaded, and leave a vanilla bobber alone", forOthers >= 2 && DivePools.find(Fluids.LAVA.defaultFluidState(), hook) == null, forOthers + " pool(s)");

        // Floating or sinking: a real vanilla bobber dropped into water must be seen to float within a second,
        // however it arrives; dropped into lava it sinks, and must never be taken for floating.
        floatTest(level, angler);

        // Handing out a catch: loot modifiers, the fished event, rod wear.
        angler.setPos(at.x, at.y, at.z);
        angler.setItemInHand(InteractionHand.MAIN_HAND, rod);
        check("luck / lure of a plain rod", Platform.luck(angler, rod) == 0 && Platform.lure(angler, rod) == 0,
                Platform.luck(angler, rod) + " / " + Platform.lure(angler, rod));
        DiveServer.Session session = new DiveServer.Session(1, hook, pool, List.of(), level.getGameTime());
        FishingHook out = TestKit.cast(angler, level, 0, 0); // the angler's bobber while the dive runs
        DiveServer.award(angler, session, new ItemStack(Items.COD));
        check("a catch wears the rod by 1 (the rod reels itself in)", rod.getDamageValue() == 1, "damage " + rod.getDamageValue());
        check("the angler's bobber is put back after the rod reels in", angler.fishing == out, String.valueOf(angler.fishing));
        boolean reeled = DiveServer.reelIn(angler, level, InteractionHand.MAIN_HAND, rod, 2);
        check("a vanilla rod reels in through its own code (not the fallback)", reeled && rod.getDamageValue() == 3 && angler.fishing == out,
                "reeled " + reeled + ", damage " + rod.getDamageValue());

        // The bobber's own luck and lure (what the rod cast it with: Aquaculture's hooks and bait add to them),
        // counted as the higher of that and the rod's enchantments.
        FishingHook cast = TestKit.cast(angler, level, 3, 2 * TestKit.LURE);
        check("the luck and lure a bobber was cast with are read", Platform.hookLuck(cast) == 3 && Platform.hookLure(cast) == 2,
                Platform.hookLuck(cast) + " / " + Platform.hookLure(cast));
        ItemStack lucky = new ItemStack(Items.FISHING_ROD);
        TestKit.luckOfTheSea(level, lucky, 2);
        TestKit.lure(level, lucky, 3);
        FishingHook plain = TestKit.cast(angler, level, 0, 0);
        int a = DiveServer.luck(angler, lucky, cast), b = DiveServer.luck(angler, lucky, plain);
        int c = DiveServer.lure(angler, lucky, cast), d = DiveServer.lure(angler, lucky, plain);
        check("luck and lure are the higher of the rod's enchantments and the bobber's", a == 3 && b == 2 && c == 3 && d == 3,
                "luck " + a + " / " + b + ", lure " + c + " / " + d);
        cast.discard();
        plain.discard();

        // Another mod's tackle, read by reflection (stand-ins shaped like Aquaculture's bobber and hooks).
        FishingHook vanilla = TestKit.cast(angler, level, 0, 0);
        Gear none = HookExtras.gear(vanilla);
        check("a plain bobber has no tackle effects", none.equals(Gear.NONE) && HookExtras.doubleChance(vanilla) == 0 && HookExtras.catchSound(vanilla) == null, String.valueOf(none));
        vanilla.discard();
        AquaLike heavy = new AquaLike(level, new AquaLike.Hook(new Vec3(0.6, 0.15, 0.6), 0, 0, 0.10, null), TestKit.dyed(new ItemStack(Items.LEATHER_HELMET), 0xA06540));
        AquaLike light = new AquaLike(level, new AquaLike.Hook(new Vec3(1.5, 1.0, 1.5), 35, 70, 0, net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL.value()), ItemStack.EMPTY);
        Gear h = HookExtras.gear(heavy), l = HookExtras.gear(light);
        boolean heavyOk = Math.abs(h.sink() - 1.3F) < 0.01F && Math.abs(h.steer() - 0.85F) < 0.01F && Math.abs(h.flow() - 0.6F) < 0.01F
                && h.reach() == 1F && h.lineColor() == (0xCC000000 | 0xA06540);
        boolean lightOk = l.sink() == 1F && Math.abs(l.steer() - 1.3F) < 0.01F && Math.abs(l.flow() - 1.3F) < 0.01F
                && Math.abs(l.reach() - (float) Math.sqrt(52.5 / 30)) < 0.01F && l.lineColor() == 0;
        check("hook weight, bite window and line colour become dive effects", heavyOk && lightOk, h + " / " + l);
        check("double catch chance and catch sound are read", HookExtras.doubleChance(heavy) == 0.10 && HookExtras.doubleChance(light) == 0
                && HookExtras.catchSound(light) == net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL.value() && HookExtras.catchSound(heavy) == null, "");
        DiveStart geared = new DiveStart(5, 7L, "water", new int[8], List.of(), List.of(), h);
        check("tackle effects survive the network", h.equals(NetTest.roundTrip(geared, server).gear()), String.valueOf(NetTest.roundTrip(geared, server).gear()));
        heavy.discard();
        light.discard();
        out.discard();

        // Void: a pool with no liquid, for one bobber type hanging in the air over open void (as Ore Fish Farm's does).
        DivePools.Pool voidPool = DivePools.parse("selftest", "v", com.google.gson.JsonParser.parseString(
                "{\"hook\": \"minecraft:fishing_bobber\", \"theme\": \"void\", \"loot_table\": \"minecraft:gameplay/fishing\"}"));
        check("a pool with no liquid matches its bobber only out of any liquid", voidPool.air()
                && voidPool.matches(Fluids.EMPTY.defaultFluidState(), hook) && !voidPool.matches(Fluids.WATER.defaultFluidState(), hook)
                && !pool.air(), "");
        boolean shipped = false;
        for (DivePools.Pool p : DivePools.all()) if (p.air() && "void".equals(p.theme()) && "orefishfarm:fishing_hook".equals(p.hook())) shipped = true;
        check("the void pool for Ore Fish Farm's bobber is loaded", shipped, "");
        ServerLevel end = server.getLevel(net.minecraft.world.level.Level.END);
        if (end == null) check("the End is loaded", false, "");
        else {
            SampleHook hang = new SampleHook(end, new Vec3(500.5, 64, 500.5), true);
            hang.setDeltaMovement(Vec3.ZERO);
            DiveServer.Settle still = new DiveServer.Settle(hang.getId());
            boolean early = still.hovering(hang), hovered = false;
            for (int n = 0; n < 8 && !hovered; n++) hovered = still.hovering(hang);
            SampleHook falling = new SampleHook(end, new Vec3(500.5, 64, 500.5), true);
            falling.setDeltaMovement(0, -0.3, 0);
            DiveServer.Settle fall = new DiveServer.Settle(falling.getId());
            boolean fallHover = false;
            for (int n = 0; n < 8; n++) fallHover |= fall.hovering(falling);
            level.getChunk(0, 0);
            int groundY = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, 4, 4);
            SampleHook overGround = new SampleHook(level, new Vec3(4.5, groundY + 4, 4.5), true);
            overGround.setDeltaMovement(Vec3.ZERO);
            DiveServer.Settle ground = new DiveServer.Settle(overGround.getId());
            boolean groundHover = false;
            for (int n = 0; n < 8; n++) groundHover |= ground.hovering(overGround);
            check("a bobber hanging still over open void hovers (not at once, not falling, not over ground)",
                    !early && hovered && !fallHover && !groundHover, "early " + early + ", hovered " + hovered + ", falling " + fallHover + ", over ground " + groundHover);
        }
        List<DiveServer.Entry> voidEntries = new ArrayList<>();
        DiveStart voidStart = DiveServer.fill(level, 99L, rod, hook, voidPool, 0, 0, 77, voidEntries);
        int outside = 0, wrongKind = 0, swimmers = 0;
        if (voidStart != null) {
            for (int i = 0; i < voidStart.pos().size(); i++) {
                float[] p = voidStart.pos().get(i);
                if (Math.abs(p[0]) > DiveSpace.FIELD_W / 2F || p[1] < 0 || p[1] > DiveSpace.FIELD_H) outside++;
                boolean isFish = voidStart.stacks().get(i).is(net.minecraft.tags.ItemTags.FISHES);
                if (DiveSpace.swims(p)) swimmers++;
                if (isFish != DiveSpace.swims(p) || !isFish && p[5] != DiveSpace.DRIFT) wrongKind++;
            }
        }
        check("void dives fill the field: fish swim, the rest drift", voidStart != null && "void".equals(voidStart.theme())
                && voidStart.pos().size() >= 6 && outside == 0 && wrongKind == 0 && swimmers > 0,
                voidStart == null ? "nothing" : voidStart.pos().size() + " catches, " + swimmers + " swimming, " + outside + " outside, " + wrongKind + " wrong kind");
        if (voidStart != null) {
            DiveStart voidBack = NetTest.roundTrip(voidStart, server);
            boolean voidSame = "void".equals(voidBack.theme()) && voidBack.pos().size() == voidStart.pos().size();
            for (int i = 0; voidSame && i < voidStart.pos().size(); i++) voidSame = java.util.Arrays.equals(voidBack.pos().get(i), voidStart.pos().get(i));
            check("void start message round trip", voidSame, "");
        }
        // Riders: bottom feeders sit on the platforms, inside the field, and stay on their side as the rock turns.
        int seats = 0, badSeats = 0;
        float[] seat = new float[3], rock = new float[3];
        for (long s = 0; s < 200; s++) {
            List<DiveSpace.Platform> platforms = DiveSpace.platforms(s);
            for (DiveSpace.Spot spot : DiveSpace.riders(s, new java.util.Random(s))) {
                float[] p = spot.p();
                seats++;
                for (float t = 0; t < 30; t += 1.7F) {
                    platforms.get((int) p[3]).seat((int) p[2], t, seat);
                    platforms.get((int) p[3]).at(t, rock);
                    if (Math.abs(seat[0]) > DiveSpace.FIELD_W / 2F - 10 || seat[1] < 60 || seat[1] > DiveSpace.FIELD_H - 10
                            || Math.abs(Math.hypot(seat[0] - rock[0], seat[1] - rock[1]) - DiveSpace.SEAT_R) > 0.1) badSeats++;
                }
            }
        }
        check("void riders sit on their rocks", seats >= 600 && badSeats == 0, seats + " riders, " + badSeats + " out of place");
        angler.fishing = null;
    }

    /** A stand-in shaped like Aquaculture's bobber (public getHook / hasHook / getFishingLine), for the reflection checks. */
    public static final class AquaLike extends FishingHook {
        private final Hook hook;
        private final ItemStack line;

        AquaLike(ServerLevel level, Hook hook, ItemStack line) {
            super(net.minecraft.world.entity.EntityTypes.FISHING_BOBBER, level);
            this.hook = hook;
            this.line = line;
        }

        public Hook getHook() {
            return hook;
        }

        public boolean hasHook() {
            return hook != null;
        }

        public ItemStack getFishingLine() {
            return line;
        }

        /** Like Aquaculture's {@code Hook}. */
        public record Hook(Vec3 getWeight, int getMinCatchable, int getMaxCatchable, double getDoubleCatchChance,
                           net.minecraft.sounds.SoundEvent getCatchSound) {
        }
    }
}
