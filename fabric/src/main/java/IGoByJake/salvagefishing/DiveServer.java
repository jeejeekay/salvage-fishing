package IGoByJake.salvagefishing;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * The server half of a dive. When a player's bobber settles in a liquid that has a {@link DivePools pool}, the
 * shaft is filled from that pool's loot table and sent to the player. The client plays it and reports back what
 * the hook touched; the server checks the report and hands out the catch the way vanilla fishing does
 * (ItemFishedEvent, the fishing advancement trigger, XP, a fish stat, one point of rod wear).
 *
 * <h2>Filling the shaft</h2>
 * The loot table (with every loot modifier, as normal fishing) is rolled {@link #SAMPLES} times with a stand-in
 * bobber. Each item's share of those rolls is its weight. At depth fraction d a weight w becomes
 * w^(1 - 1.6 d): normal at the top, all equal a bit past halfway, rare things favoured at the bottom.
 *
 * <h2>Lava</h2>
 * A pool with the lava theme is laid out differently ({@link DiveLava}): a wide channel with rocks standing in it,
 * fish going round loops and dragging a current behind them that pushes the hook.
 *
 * <h2>Lure</h2>
 * The rod's Lure level packs the swimming fish closer together (more fish per dive); see {@link #start}.
 *
 * <h2>The catch</h2>
 * The snagged stack is passed through the loot modifiers once more under the table id {@code salvagefishing:catch},
 * this time with the real bobber and its angler, so modifiers that act on the angler (a mod putting a fish
 * straight into the player's bucket, say) still work.
 *
 * <p>This class is the same on every Minecraft version; anything the game or the mod loader spells differently
 * between versions goes through {@link Platform}.
 */
public final class DiveServer {
    /** How far above the floor the swimming fish stop, in px (16 px = 1 m on the depth gauge). */
    static final int FISH_CLEAR = 75;
    /** Fish that rest in coves and on shelves instead of swimming. */
    public static final TagKey<Item> BOTTOM_FEEDERS = Platform.itemTag(Platform.MODID + ":bottom_feeders");
    /** Fish that swim fast round a square, turning 90 degrees at each corner. */
    public static final TagKey<Item> FAST_SWIMMERS = Platform.itemTag(Platform.MODID + ":fast_swimmers");
    /** The table id loot modifiers see when a catch is handed out. */
    public static final String CATCH_ID = Platform.MODID + ":catch";
    static final int SAMPLES = 200;
    /** Catches are at least this far apart in depth (each is 24 tall). */
    static final int MIN_SPACING = 32;

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Map<UUID, Settle> PENDING = new HashMap<>();

    /**
     * Tells a bobber that is floating in a liquid from one that is only falling through it (a rod that can't fish
     * lava cast into lava, a lava-only bobber cast into water): a pool goes by the liquid and the bobber's type, and
     * neither says whether this bobber can fish here.
     *
     * <p>A floating bobber is pushed back up by the liquid, so its fall stops within a few ticks of landing; one
     * that sinks keeps falling until it lies on the bottom. So: the bobber has stopped falling at least once since
     * it entered the liquid, and has then stayed in it, off the bottom, for two ticks (two, because some mods swap
     * the bobber for another as it lands).
     */
    static final class Settle {
        final int hook;
        private boolean stoppedFalling;
        private int ticks;

        Settle(int hook) {
            this.hook = hook;
        }

        /** Call once a tick while the bobber is in the pool's liquid. True once it is floating. */
        /**
         * In the air: still (hardly moving) for five ticks running, not on anything, and nothing at all under it for
         * 512 blocks (open void). Ore Fish Farm's void bobber drops a little and then hangs like that.
         */
        boolean hovering(FishingHook bobber) {
            if (bobber.onGround() || bobber.getDeltaMovement().lengthSqr() > 0.0004D) {
                ticks = 0;
                return false;
            }
            return ++ticks >= 5 && overVoid(bobber);
        }

        static boolean overVoid(FishingHook bobber) {
            net.minecraft.core.BlockPos.MutableBlockPos p = bobber.blockPosition().mutable();
            int y0 = p.getY();
            for (int y = y0 - 1; y > y0 - 512; y--) if (!bobber.level().isEmptyBlock(p.setY(y))) return false;
            return true;
        }

        boolean floating(FishingHook bobber) {
            if (bobber.onGround()) {
                ticks = 0;
                return false;
            }
            if (bobber.getDeltaMovement().y > -0.02D) stoppedFalling = true;
            return stoppedFalling && ++ticks >= 2;
        }
    }
    private static int nextId = 1;
    private static final Logger LOG = com.mojang.logging.LogUtils.getLogger();

    record Entry(ItemStack stack, float x, float y) {
    }

    static final class Session {
        final int id;
        final FishingHook hook;
        final DivePools.Pool pool;
        final List<Entry> entries;
        final long startTick;

        Session(int id, FishingHook hook, DivePools.Pool pool, List<Entry> entries, long startTick) {
            this.id = id;
            this.hook = hook;
            this.pool = pool;
            this.entries = entries;
            this.startTick = startTick;
        }
    }

    private DiveServer() {
    }

    /** Once per tick for each player on the server (the version's mod class calls this at the end of the tick). */
    public static void tick(ServerPlayer player) {
        UUID id = player.getUUID();
        Session s = SESSIONS.get(id);
        if (s != null) {
            long max = (long) ((DiveCourse.DEPTH / DiveCourse.SPEED + 40) * 20);
            String why = s.hook.isRemoved() ? "the bobber was removed"
                    : player.fishing != s.hook ? "the player's bobber changed"
                    : player.level().getGameTime() - s.startTick > max ? "timed out" : null;
            if (why != null) end(player, s, true, why);
            return;
        }
        FishingHook hook = player.fishing;
        if (hook == null || hook.isRemoved() || hook instanceof SampleHook) {
            PENDING.remove(id);
            return;
        }
        FluidState fluid = hook.level().getFluidState(hook.blockPosition());
        DivePools.Pool pool = DivePools.find(fluid, hook);
        if (pool == null) {
            PENDING.remove(id);
            return;
        }
        // Wait until it is floating there (see Settle): any normal bobber of any mod starts a dive this way. A pool
        // with no liquid waits for its bobber to hang still in the air over open void instead.
        Settle settle = PENDING.get(id);
        if (settle == null || settle.hook != hook.getId()) PENDING.put(id, settle = new Settle(hook.getId()));
        if (pool.air() ? !settle.hovering(hook) : !settle.floating(hook)) return;
        PENDING.remove(id);
        start(player, hook, pool);
    }

    public static void logout(UUID player) {
        Session s = SESSIONS.remove(player);
        if (s != null && !s.hook.isRemoved()) s.hook.discard();
        PENDING.remove(player);
        lastEnd.remove(player);
    }

    private static ItemStack rodOf(ServerPlayer player) {
        ItemStack main = player.getMainHandItem();
        if (Platform.isRod(main)) return main;
        ItemStack off = player.getOffhandItem();
        return Platform.isRod(off) ? off : ItemStack.EMPTY;
    }

    private static InteractionHand handOf(ServerPlayer player) {
        return Platform.isRod(player.getMainHandItem()) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
    }

    /** The table for this dimension ({@code <table>/<dimension namespace>/<dimension path>}) if a pack has one, else the table itself. */
    /**
     * The id of the table a pool fills the shaft from in this dimension: its Nether table in the Nether (see
     * {@link DivePools}: by dimension id, or by "has a ceiling"), if it names one and that table exists; else its
     * main table. {@link #tableFor(ServerLevel, String)} then looks for that table's per-dimension variant.
     */
    static String tableName(ServerLevel level, DivePools.Pool pool) {
        if (pool.netherTable() == null) return pool.table();
        boolean nether = pool.netherByCeiling() ? level.dimensionType().hasCeiling() : "minecraft:the_nether".equals(Platform.dimensionId(level));
        return nether && tableFor(level, pool.netherTable()) != LootTable.EMPTY ? pool.netherTable() : pool.table();
    }

    static LootTable tableFor(ServerLevel level, String base) {
        String dim = Platform.dimensionId(level);
        LootTable t = Platform.lootTable(level, base + "/" + dim.replace(':', '/'));
        return t != LootTable.EMPTY ? t : Platform.lootTable(level, base);
    }

    /**
     * The luck a catch is rolled with: the higher of the rod's Luck of the Sea and the luck the bobber was cast with,
     * plus the player's own luck (potions). The bobber's value is what the rod decided when it cast: vanilla's and
     * most mods' rods put Luck of the Sea there, and some add their own (an Aquaculture gold or glowstone hook +1).
     * The higher of the two, not the sum, so the enchantment is never counted twice and never missed when a mod
     * casts with 0.
     */
    static int luck(ServerPlayer player, ItemStack rod, FishingHook hook) {
        return Math.max(Platform.luck(player, rod), Platform.hookLuck(hook)) + (int) player.getLuck();
    }

    /** The Lure level a dive is laid out with, the same way as {@link #luck}: Aquaculture's bait and Neptunium rods add to it (Aquaculture stops at 5). */
    static int lure(ServerPlayer player, ItemStack rod, FishingHook hook) {
        return Math.max(0, Math.max(Platform.lure(player, rod), Platform.hookLure(hook)));
    }

    private static void start(ServerPlayer player, FishingHook hook, DivePools.Pool pool) {
        ServerLevel level = Platform.level(player);
        ItemStack rod = rodOf(player);
        if (rod.isEmpty()) return;
        List<Entry> entries = new ArrayList<>();
        DiveStart start = fill(level, level.getRandom().nextLong(), rod, new SampleHook(hook), pool,
                luck(player, rod, hook), lure(player, rod, hook), nextId, entries);
        if (start == null) return; // nothing down there: leave it as normal fishing
        start = start.withGear(HookExtras.gear(hook));
        nextId++;
        SESSIONS.put(player.getUUID(), new Session(start.id(), hook, pool, entries, level.getGameTime()));
        Platform.sendStart(player, start);
        level.playSound(null, hook.getX(), hook.getY(), hook.getZ(), SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.NEUTRAL, 0.6F, 0.8F);
    }

    /**
     * Works out what is in the shaft for one dive. Null when the pool's table gives nothing.
     *
     * @param sample  the stand-in bobber the table is rolled with
     * @param lure    the rod's Lure level
     * @param entries filled with what was placed, in the order the client gets it
     */
    static DiveStart fill(ServerLevel level, long seed, ItemStack rod, SampleHook sample, DivePools.Pool pool,
                          int luck, int lure, int id, List<Entry> entries) {
        Random r = new Random(seed ^ 0x5DEECE66DL);
        DiveCourse course = new DiveCourse(seed, DiveCourse.isLava(pool.theme()));

        // What's in this water: roll the table many times with a stand-in bobber.
        LootTable table = tableFor(level, tableName(level, pool));
        LootParams params = Platform.fishingParams(level, sample.position(), rod, sample, null, luck);
        Map<Item, Group> groups = new LinkedHashMap<>();
        int total = 0;
        for (int i = 0; i < SAMPLES; i++) {
            for (ItemStack st : table.getRandomItems(params)) {
                if (st.isEmpty()) continue;
                Group g = groups.computeIfAbsent(st.getItem(), k -> new Group());
                g.count++;
                total++;
                if (g.stacks.size() < 8) g.stacks.add(st.copy());
            }
        }
        if (groups.isEmpty()) return null;
        List<Group> list = new ArrayList<>(groups.values());

        // Bottom feeders (#salvagefishing:bottom_feeders) rest at the back of coves (shelves are for everything else).
        // Other fish (#minecraft:fishes) swim in the open water: fast swimmers (#salvagefishing:fast_swimmers) lap a
        // square, turning 90 degrees at each corner; the rest go back and forth. Everything else (junk, treasure,
        // loot boxes) rests on the rock shelves, one or two to a shelf.
        List<Group> fish = new ArrayList<>(), others = new ArrayList<>(), bottoms = new ArrayList<>();
        for (Group g : list) {
            ItemStack first = g.stacks.get(0);
            (first.is(BOTTOM_FEEDERS) ? bottoms : first.is(ItemTags.FISHES) ? fish : others).add(g);
        }
        List<Group> resting = others;

        List<float[]> pos = new ArrayList<>();
        if (DiveSpace.isVoid(pool.theme())) return fillVoid(Platform.dimensionId(level).equals("minecraft:the_end") ? DiveSpace.END_STONE : DiveSpace.OBSIDIAN, id, seed, pool, r, lure, fish, others, bottoms, entries, pos);
        if (course.lava()) fillLava(course, r, lure, fish, others, bottoms, entries, pos);
        List<Float> taken = new ArrayList<>();
        for (DiveCourse.Cove cv : course.coves()) {
            List<Group> from = bottoms.isEmpty() ? others : bottoms;
            if (from.isEmpty()) continue;
            ItemStack st = pick(from, cv.restY() / DiveCourse.DEPTH, r);
            entries.add(new Entry(st, cv.restX(), cv.restY()));
            pos.add(new float[]{cv.restX(), cv.restY(), 0, 0, r.nextFloat(), 0, cv.side() < 0 ? 1 : 0}); // in a left-wall cove it faces right, out of the cove
            taken.add(cv.restY());
        }
        for (DiveCourse.Shelf sh : course.shelves()) {
            int room = sh.room();
            if (resting.isEmpty() || room == 0) continue;
            float iy = sh.top() - 12;
            float lo = Math.min(sh.base(), sh.tip()) + 12, hi = Math.max(sh.base(), sh.tip()) - 12;
            int n = room == 2 && r.nextFloat() < 0.5F ? 2 : 1;
            for (int k = 0; k < n; k++) {
                float x = n == 1 ? lo + r.nextFloat() * (hi - lo) : (k == 0 ? lo : hi);
                ItemStack st = pick(resting, iy / DiveCourse.DEPTH, r);
                entries.add(new Entry(st, x, iy));
                pos.add(new float[]{x, iy, 0, 0, 0, 0, 0});
            }
            taken.add(iy);
        }
        // Lure packs the swimmers closer: each level takes 18 px off the random gap between them (65 at Lure 0, 11 at
        // Lure III), and the first starts a little higher, so a Lure III rod meets about twice as many fish.
        int gapRoll = Math.max(6, 65 - 18 * lure);
        float y = 110 + r.nextInt(50) - 12 * Math.min(lure, 3);
        // No swimmers in the last FISH_CLEAR of the dive: the shaft narrows there, and a fish could fill the whole
        // channel above the floor treasure.
        while (y < DiveCourse.DEPTH - FISH_CLEAR && !course.lava()) {
            float frac = y / DiveCourse.DEPTH;
            float iy = y;
            ItemStack st = fish.isEmpty() ? ItemStack.EMPTY : pick(fish, frac, r);
            boolean fast = st.is(FAST_SWIMMERS);
            float ry = fast ? 10 + r.nextFloat() * 12 : 0; // a fast swimmer's square is this far above and below its centre
            boolean clear = true;
            for (float t : taken) if (Math.abs(t - iy) < MIN_SPACING + ry) clear = false;
            float lo = course.leftMax(iy - ry - 14, iy + ry + 14) + 14, hi = course.rightMin(iy - ry - 14, iy + ry + 14) - 14;
            if (clear && hi > lo && !st.isEmpty() && iy + ry < DiveCourse.DEPTH - FISH_CLEAR) {
                float range = Math.min((hi - lo) / 2F, (fast ? 16 : 12) + r.nextFloat() * (fast ? 30 : 40));
                float centre = lo + range + r.nextFloat() * (hi - lo - 2 * range);
                float speed = fast ? 60 + r.nextFloat() * 30 : 14 + r.nextFloat() * 26;
                entries.add(new Entry(st, centre, iy));
                pos.add(new float[]{centre, iy, range, speed, r.nextFloat(), fast ? 2 : 1, ry});
                taken.add(iy);
            }
            y += MIN_SPACING + r.nextInt(gapRoll) + 2 * ry;
        }

        // The floor treasure: one roll of the pool's floor table, resting in the middle of the floor.
        LootTable floorTable = tableFor(level, pool.floorTable());
        if (floorTable == LootTable.EMPTY && pool.floorDefault() != null) floorTable = tableFor(level, pool.floorDefault());
        if (floorTable != LootTable.EMPTY) {
            for (ItemStack st : floorTable.getRandomItems(params)) {
                if (st.isEmpty()) continue;
                float fx = course.floorX(), fy = DiveCourse.DEPTH - 12;
                entries.add(new Entry(st, fx, fy));
                pos.add(new float[]{fx, fy, 0, 0, 0, 0, 0});
                break;
            }
        }

        List<ItemStack> stacks = new ArrayList<>();
        for (Entry e : entries) stacks.add(e.stack());
        return new DiveStart(id, seed, pool.theme(), pool.colors(), stacks, pos);
    }

    /**
     * A void dive's catches (see {@link DiveSpace}): fish dart about the field and leave trails; bottom
     * feeders sit on big floating rocks ({@code rock}: end stone in the End, obsidian elsewhere), turning with them; everything else drifts and spins. No floor treasure: the void has no floor.
     */
    private static DiveStart fillVoid(int rock, int id, long seed, DivePools.Pool pool, Random r, int lure, List<Group> fish,
                                      List<Group> others, List<Group> bottoms, List<Entry> entries, List<float[]> pos) {
        List<DiveSpace.Spot> spots = new ArrayList<>(DiveSpace.layout(r, lure, !fish.isEmpty(), !others.isEmpty()));
        if (!bottoms.isEmpty()) spots.addAll(DiveSpace.riders(seed, r, rock));
        for (DiveSpace.Spot spot : spots) {
            float[] p = spot.p();
            ItemStack st = pick(spot.swims() ? fish : p[5] == DiveSpace.RIDE ? bottoms : others, p[1] / DiveSpace.FIELD_H, r);
            if (spot.swims() && st.is(FAST_SWIMMERS)) p[3] *= 1.3F;
            entries.add(new Entry(st, p[0], p[1]));
            pos.add(p);
        }
        List<ItemStack> stacks = new ArrayList<>();
        for (Entry e : entries) stacks.add(e.stack());
        return new DiveStart(id, seed, pool.theme(), pool.colors(), stacks, pos);
    }

    /**
     * A lava dive's catches (see {@link DiveLava}): fish swim round loops, dragging a current behind them; everything
     * else, bottom feeders too, rests on top of the standing rocks (about two rocks in three have something).
     */
    private static void fillLava(DiveCourse course, Random r, int lure, List<Group> fish, List<Group> others,
                                 List<Group> bottoms, List<Entry> entries, List<float[]> pos) {
        List<Group> resting = new ArrayList<>(others);
        resting.addAll(bottoms);
        for (DiveLava.Spot spot : DiveLava.layout(course, r, lure, !fish.isEmpty(), !resting.isEmpty(), DiveCourse.DEPTH - FISH_CLEAR)) {
            float[] p = spot.p();
            ItemStack st = pick(spot.swims() ? fish : resting, p[1] / DiveCourse.DEPTH, r);
            if (spot.swims()) p[3] *= st.is(FAST_SWIMMERS) ? 70 + r.nextFloat() * 25 : 30 + r.nextFloat() * 22;
            entries.add(new Entry(st, p[0], p[1]));
            pos.add(p);
        }
    }

    private static final class Group {
        int count;
        final List<ItemStack> stacks = new ArrayList<>();
    }

    private static ItemStack pick(List<Group> list, float frac, Random r) {
        double exp = 1.0 - 1.6 * frac;
        double total = 0;
        double[] w = new double[list.size()];
        for (int i = 0; i < w.length; i++) {
            w[i] = Math.pow(list.get(i).count, exp);
            total += w[i];
        }
        double x = r.nextDouble() * total;
        Group g = list.get(list.size() - 1);
        for (int i = 0; i < w.length; i++) {
            x -= w[i];
            if (x <= 0) {
                g = list.get(i);
                break;
            }
        }
        return g.stacks.get(r.nextInt(g.stacks.size())).copy();
    }

    /** What the client reports: 0 = caught entry {@code index}, 1 = hit the rock or ran out of line, 2 = reeled in. */
    public static void onResult(ServerPlayer player, int sessionId, int kind, int index) {
        Session s = SESSIONS.get(player.getUUID());
        if (s == null || s.id != sessionId) {
            if (kind == 0) {
                if (s == null) refuse(player, "ended", "the dive had already ended on the server (" + lastEnd.getOrDefault(player.getUUID(), "unknown") + ")");
                else refuse(player, "ended", "it was for an older dive");
            }
            return;
        }
        SESSIONS.remove(player.getUUID());
        if (kind == 0) {
            if (index < 0 || index >= s.entries.size()) refuse(player, "invalid", "no such catch (" + index + ")");
            else {
                Entry e = s.entries.get(index);
                float seconds = (player.level().getGameTime() - s.startTick) / 20F;
                float earliest = e.y() / DiveCourse.SPEED * 0.3F - 2F; // a loose sanity check only
                if (seconds < earliest) refuse(player, "invalid", String.format("too early (%.1f s, needs %.1f s)", seconds, earliest));
                else award(player, s, e.stack().copy());
            }
        }
        if (!s.hook.isRemoved()) s.hook.discard();
    }

    /** Why the last dive ended on the server, for the message when a late catch arrives. */
    private static final Map<UUID, String> lastEnd = new HashMap<>();

    /**
     * A catch that didn't pay out: a short translatable line for the player ({@code salvagefishing.refused.<reason>})
     * and the details in the log, so problems can be reported.
     */
    private static void refuse(ServerPlayer player, String reason, String why) {
        LOG.warn("Salvage Fishing: {}'s catch was not given: {}", player.getScoreboardName(), why);
        player.sendSystemMessage(Component.translatable("salvagefishing.refused." + reason).withStyle(ChatFormatting.GRAY));
    }

    /** Something odd about a catch that was still given: log only. */
    private static void note(ServerPlayer player, String what) {
        LOG.warn("Salvage Fishing: {}'s catch: {}", player.getScoreboardName(), what);
    }

    private static void end(ServerPlayer player, Session s, boolean tell, String why) {
        SESSIONS.remove(player.getUUID());
        lastEnd.put(player.getUUID(), why);
        LOG.debug("Salvage Fishing: {}'s dive ended on the server: {}", player.getScoreboardName(), why);
        if (!s.hook.isRemoved()) s.hook.discard();
        if (tell) Platform.sendEnd(player, s.id);
    }

    static void award(ServerPlayer player, Session s, ItemStack stack) {
        ServerLevel level = Platform.level(player);
        FishingHook hook = s.hook;
        ItemStack rod = rodOf(player);
        if (rod.isEmpty()) {
            refuse(player, "no_rod", "no fishing rod in hand");
            return;
        }
        if (hook.isRemoved()) note(player, "the bobber was already gone (giving the catch anyway)");
        LootParams params = Platform.fishingParams(level, hook.position(), rod, hook, player, luck(player, rod, hook));
        ObjectArrayList<ItemStack> loot = new ObjectArrayList<>();
        loot.add(stack);
        ItemStack original = stack.copy();
        loot = Platform.modifyLoot(CATCH_ID, loot, params);
        if (loot.stream().allMatch(ItemStack::isEmpty)) {
            note(player, "a loot modifier emptied it (giving the original)");
            loot = new ObjectArrayList<>();
            loot.add(original);
        }

        // The loader's "item fished" event, as for normal fishing: other mods can cancel it or change the rod's wear.
        // A cancelled catch still wears the rod by what the event asks, as in vanilla: Nether Depths Upgrade cancels
        // every catch from its bobber, hands the catch out itself (its fish as live mobs) and asks for the wear.
        InteractionHand hand = handOf(player);
        int fished = Platform.fished(loot, hook);
        if (fished < 0) {
            LOG.debug("Salvage Fishing: {}'s catch was cancelled by another mod (it handed the catch out itself, or nothing)", player.getScoreboardName());
            int wear = -1 - fished;
            if (wear > 0 && !reelIn(player, level, hand, rod, wear)) Platform.wearRod(player, rod, hand, wear);
            return;
        }
        int rodDamage = fished;
        CriteriaTriggers.FISHING_ROD_HOOKED.trigger(player, rod, hook, loot);
        for (ItemStack st : loot) {
            if (st.isEmpty()) continue;
            give(player, level, s, hook, st);
            level.addFreshEntity(new ExperienceOrb(level, player.getX(), player.getY() + 0.5D, player.getZ() + 0.5D, level.getRandom().nextInt(6) + 1));
            if (st.is(ItemTags.FISHES)) player.awardStat(Stats.FISH_CAUGHT, 1);
        }
        // The hook's own catch sound (Aquaculture's note hook), played the way Aquaculture plays it.
        net.minecraft.sounds.SoundEvent catchSound = HookExtras.catchSound(hook);
        if (catchSound != null) level.playSound(null, player.blockPosition(), catchSound, SoundSource.NEUTRAL, 0.1F, 0.1F);
        // A double hook (Aquaculture: 10%, Lava Fishing's double obsidian: 15%): a second roll of the same table, as
        // Aquaculture does it: through the fished event (no rod wear for it), then handed out; no XP or stat.
        double twice = HookExtras.doubleChance(hook);
        if (twice > 0 && level.getRandom().nextDouble() < twice) {
            ObjectArrayList<ItemStack> extra = new ObjectArrayList<>(tableFor(level, tableName(level, s.pool)).getRandomItems(params));
            extra.removeIf(ItemStack::isEmpty);
            if (!extra.isEmpty() && Platform.fished(extra, hook) >= 0) {
                for (ItemStack st : extra) if (!st.isEmpty()) give(player, level, s, hook, st);
                level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.NEUTRAL, 0.25F, 1.0F);
            }
        }
        Platform.useBait(player, rod);
        if (!reelIn(player, level, hand, rod, Math.max(1, rodDamage))) {
            Platform.wearRod(player, rod, hand, Math.max(1, rodDamage));
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.NEUTRAL, 1.0F, 1.0F);
        }
    }

    /** Hands one caught stack out: straight into the inventory for a {@code direct} pool, else flung at the player. */
    private static void give(ServerPlayer player, ServerLevel level, Session s, FishingHook hook, ItemStack st) {
        if (s.pool.direct()) {
            if (!player.getInventory().add(st)) {
                ItemEntity drop = new ItemEntity(level, player.getX(), player.getY() + 0.5, player.getZ(), st);
                drop.setNoPickUpDelay();
                level.addFreshEntity(drop);
            }
        } else {
            ItemEntity item = new ItemEntity(level, hook.getX(), hook.getY(), hook.getZ(), st);
            double dx = player.getX() - hook.getX(), dy = player.getY() - hook.getY(), dz = player.getZ() - hook.getZ();
            item.setDeltaMovement(dx * 0.1D, dy * 0.1D + Math.sqrt(Math.sqrt(dx * dx + dy * dy + dz * dz)) * 0.08D, dz * 0.1D);
            level.addFreshEntity(item);
        }
    }

    /**
     * Lets the rod reel in as it does after a normal catch, so it wears itself (and plays its sound) its own way:
     * see {@link ReelHook}. False if the rod didn't reel in (a rod whose code ignores a bobber that is out); the
     * caller then wears it the vanilla way. The real bobber is put back as the angler's bobber either way.
     */
    static boolean reelIn(ServerPlayer player, ServerLevel level, InteractionHand hand, ItemStack rod, int damage) {
        FishingHook real = player.fishing;
        ReelHook stand = new ReelHook(level, player, damage);
        try {
            rod.use(level, player, hand);
        } catch (RuntimeException e) {
            LOG.warn("Salvage Fishing: the rod's own reel-in failed; wearing it the vanilla way", e);
        } finally {
            if (!stand.isRemoved()) stand.discard();
            player.fishing = real != null && !real.isRemoved() ? real : null;
        }
        return stand.reeled();
    }
}
