package IGoByJake.salvagefishing;

import IGoByJake.salvagefishing.net.NetTest;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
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
                    float[] box = DivePath.of(s.pos().get(i)).bounds();
                    if (!course.clear(box[0] - 11, box[1] - 11, box[2] + 11, box[3] + 11)) blocked++;
                }
            }
            check("lava shafts fill from the base table", lavaStart != null && fewest >= 2 && wrong == 0, "fewest catches in a dive: " + fewest + ", not cooked cod or salmon: " + wrong);
            check("lava fish swim loops clear of rock", loops > 0 && blocked == 0, loops + " loops, " + blocked + " through rock");
            if (lavaStart != null) {
                DiveStart lavaBack = NetTest.roundTrip(lavaStart, server);
                boolean lavaSame = lavaBack.theme().equals("lava") && lavaBack.stacks().size() == lavaStart.stacks().size();
                for (int i = 0; lavaSame && i < lavaStart.stacks().size(); i++) lavaSame = java.util.Arrays.equals(lavaBack.pos().get(i), lavaStart.pos().get(i));
                check("lava start message round trip", lavaSame, lavaStart.stacks().size() + " catches");
            }
        }

        // Handing out a catch: loot modifiers, the fished event, rod wear.
        angler.setPos(at.x, at.y, at.z);
        angler.setItemInHand(InteractionHand.MAIN_HAND, rod);
        check("luck / lure of a plain rod", Platform.luck(angler, rod) == 0 && Platform.lure(angler, rod) == 0,
                Platform.luck(angler, rod) + " / " + Platform.lure(angler, rod));
        DiveServer.Session session = new DiveServer.Session(1, hook, pool, List.of(), level.getGameTime());
        DiveServer.award(angler, session, new ItemStack(Items.COD));
        check("a catch wears the rod by 1", rod.getDamageValue() == 1, "damage " + rod.getDamageValue());
    }
}
