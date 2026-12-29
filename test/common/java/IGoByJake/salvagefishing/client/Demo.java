package IGoByJake.salvagefishing.client;

import IGoByJake.salvagefishing.DiveCourse;
import IGoByJake.salvagefishing.DiveLava;
import IGoByJake.salvagefishing.DiveStart;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * For the build's screenshots only (never part of the released jar): started with {@code -Dsalvagefishing.demo=true},
 * the client plays a scripted dive (on top of the title screen, or in a test world on versions where items only exist
 * inside a world), moving through the views worth looking at (surface,
 * mid water, the floor, a catch, a lava dive at four depths, a miss), then closes the game. The build photographs the window
 * while it runs.
 */
public final class Demo {
    private static int ticks;
    private static DiveScreen screen;
    /** While set, a dive that ended (the hook was put somewhere it touches a fish or the rock) is set going again. */
    private static boolean hold;

    private Demo() {
    }

    /**
     * Called at the end of every client tick. {@code ready}: the game has finished loading (on versions where
     * items only exist inside a world: the player is in a world).
     */
    public static void tick(boolean ready) {
        if (System.getProperty("salvagefishing.demo") == null || !ready) return;
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        try {
            if (hold && screen != null) keepPlaying();
            script(mc);
        } catch (Throwable t) {
            t.printStackTrace();
            mark("demo-failed.txt", t.toString());
            mc.stop();
        }
    }

    private static void script(Minecraft mc) throws Exception {
        switch (ticks) {
            case 60 -> {
                mark("demo-started.txt", "ok");
                open(mc, 12345L, "water");
            }
            case 140 -> {
                jump(300);
                screen.dive.key(Dive.KEY_UP, true);             // slow: the chevrons above the hook
            }
            case 200 -> {
                screen.dive.key(Dive.KEY_UP, false);
                jump(500);
                screen.dive.key(Dive.KEY_LEFT, true);           // drifting: the chevrons beside the hook
            }
            case 230 -> screen.dive.key(Dive.KEY_LEFT, false);
            case 260 -> jump(630);
            case 320 -> end("CATCH", last());
            case 370 -> open(mc, 11L, "lava");
            case 430 -> jump(150);
            case 490 -> jump(290);
            case 550 -> jump(430);
            case 610 -> jump(570);
            case 660 -> end("FAIL", -1);
            case 700 -> open(mc, 21L, "void");                  // the void: start, just under the surface
            case 750 -> set("hy", 260F);                        // a little way down: stars, drifting things, asteroids
            case 770 -> screen.dive.key(Dive.KEY_LEFT, true);   // turning
            case 795 -> screen.dive.key(Dive.KEY_LEFT, false);
            case 830 -> behindFish();                           // following a fish: its trail
            case 880 -> {                                       // heading back up to the surface
                set("hx", 0F);
                set("hy", 70F);
                set("heading", -1.4F);
            }
            case 900 -> besidePlatform(0);                      // flying round the rocks things ride on
            case 930 -> besidePlatform(1);
            case 960 -> besidePlatform(2);
            case 985 -> end("CATCH", 0);
            case 1045 -> {
                mark("demo-done.txt", "ok");
                mc.stop();
            }
            default -> { }
        }
    }

    private static void mark(String file, String text) {
        try {
            Files.writeString(Path.of(file), text);
        } catch (java.io.IOException e) {
            e.printStackTrace();
        }
    }

    private static void open(Minecraft mc, long seed, String theme) {
        screen = new DiveScreen(start(seed, theme));
        ClientDive.open(screen);
        hold = true;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void keepPlaying() throws Exception {
        Field s = field("state");
        if (!"PLAY".equals(String.valueOf(s.get(target())))) {
            s.set(target(), Enum.valueOf((Class<Enum>) s.getType(), "PLAY"));
            field("caught").setInt(target(), -1);
        }
    }

    private static int last() throws Exception {
        return ((List<?>) field("stacks").get(target())).size() - 1;
    }

    /** The dive, or, for a void dive, the space dive it hands everything to. */
    private static Object target() throws Exception {
        Field f = Dive.class.getDeclaredField("space");
        f.setAccessible(true);
        Object space = f.get(screen.dive);
        return space != null ? space : screen.dive;
    }

    private static Field field(String name) throws Exception {
        Field f = target().getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static void set(String name, float v) throws Exception {
        field(name).setFloat(target(), v);
    }

    /** Void: puts the hook beside platform i, flying round it. */
    private static void besidePlatform(int i) throws Exception {
        float[] at = new float[3];
        ((IGoByJake.salvagefishing.DiveSpace.Platform) ((List<?>) field("platforms").get(target())).get(i)).at(field("time").getFloat(target()), at);
        set("hx", at[0] - 62F);
        set("hy", at[1] - 20F);
        set("heading", 1.4F);
    }

    /** Void: puts the hook a little behind the first fish, going the same way, so its trail shows. */
    private static void behindFish() throws Exception {
        Object[] fish = (Object[]) field("fish").get(target());
        for (Object f : fish) {
            if (f == null) continue;
            Field fx = f.getClass().getDeclaredField("x"), fy = f.getClass().getDeclaredField("y");
            fx.setAccessible(true);
            fy.setAccessible(true);
            set("hx", fx.getFloat(f) - 40F);
            set("hy", Math.max(60F, fy.getFloat(f) - 20F));
            set("heading", 0.4F);
            return;
        }
    }

    /**
     * Puts the hook at this depth, in the middle of the gap between the walls there (in lava: the open spot nearest
     * the middle, since a rock may be standing there).
     */
    private static void jump(float depth) throws Exception {
        DiveCourse course = (DiveCourse) field("course").get(screen.dive);
        field("depth").setFloat(target(), depth);
        float x = (course.leftMax(depth - 4, depth + 60) + course.rightMin(depth - 4, depth + 60)) / 2F;
        for (float off = 0; course.lava() && off <= 64; off += 4) {
            if (course.clear(x + off - 6, depth - 6, x + off + 6, depth + 40)) { x += off; break; }
            if (course.clear(x - off - 6, depth - 6, x - off + 6, depth + 40)) { x -= off; break; }
        }
        field("hookX").setFloat(screen.dive, x);
        field("vx").setFloat(screen.dive, 0F);
    }

    /** Starts the catch or the miss ending. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void end(String state, int caught) throws Exception {
        hold = false;
        Field s = field("state");
        s.set(target(), Enum.valueOf((Class<Enum>) s.getType(), state));
        field("caught").setInt(target(), caught);
        field("animTime").setFloat(target(), 0F);
    }

    /** A shaft filled much as the server fills one, from a fixed list of items. */
    private static DiveStart start(long seed, String theme) {
        if (DiveCourse.isLava(theme)) return lavaStart(seed);
        if (IGoByJake.salvagefishing.DiveSpace.isVoid(theme)) return voidStart(seed, theme);
        DiveCourse course = new DiveCourse(seed);
        Random r = new Random(seed);
        Item[] resting = {Items.NAME_TAG, Items.BOW, Items.SADDLE, Items.NAUTILUS_SHELL, Items.LEATHER_BOOTS, Items.BOWL};
        Item[] swimming = {Items.COD, Items.SALMON, Items.TROPICAL_FISH};
        List<ItemStack> stacks = new ArrayList<>();
        List<float[]> pos = new ArrayList<>();
        for (DiveCourse.Cove cv : course.coves()) {
            stacks.add(new ItemStack(Items.PUFFERFISH));
            pos.add(new float[]{cv.restX(), cv.restY(), 0, 0, 0, 0, cv.side() < 0 ? 1 : 0});
        }
        for (DiveCourse.Shelf sh : course.shelves()) {
            if (sh.room() == 0) continue;
            float lo = Math.min(sh.base(), sh.tip()) + 12, hi = Math.max(sh.base(), sh.tip()) - 12;
            stacks.add(new ItemStack(resting[r.nextInt(resting.length)]));
            pos.add(new float[]{lo + r.nextFloat() * (hi - lo), sh.top() - 12, 0, 0, 0, 0, 0});
        }
        for (float y = 110; y < DiveCourse.DEPTH - 75; y += 60) {
            boolean fast = r.nextInt(3) == 0;
            float ry = fast ? 14 : 0;
            float lo = course.leftMax(y - ry - 14, y + ry + 14) + 14, hi = course.rightMin(y - ry - 14, y + ry + 14) - 14;
            if (hi <= lo) continue;
            float range = Math.min((hi - lo) / 2F, fast ? 24 : 30);
            stacks.add(new ItemStack(fast ? Items.TROPICAL_FISH : swimming[r.nextInt(2)]));
            pos.add(new float[]{(lo + hi) / 2F, y, range, fast ? 70 : 25, r.nextFloat(), fast ? 2 : 1, ry});
        }
        stacks.add(new ItemStack(Items.ENCHANTED_BOOK));
        pos.add(new float[]{course.floorX(), DiveCourse.DEPTH - 12, 0, 0, 0, 0, 0});
        return new DiveStart(1, seed, theme, new int[8], stacks, pos);
    }

    /** A void field laid out as the server lays one out: fish (one of each kind of motion) and drifting End things. */
    private static DiveStart voidStart(long seed, String theme) {
        Random r = new Random(seed);
        Item[] swimming = {Items.COD, Items.TROPICAL_FISH, Items.SALMON};
        Item[] drifting = {Items.ENDER_PEARL, Items.CHORUS_FRUIT, Items.END_STONE, Items.SHULKER_SHELL, Items.POPPED_CHORUS_FRUIT};
        List<ItemStack> stacks = new ArrayList<>();
        List<float[]> pos = new ArrayList<>();
        int kind = IGoByJake.salvagefishing.DiveSpace.DART;
        for (IGoByJake.salvagefishing.DiveSpace.Spot s : IGoByJake.salvagefishing.DiveSpace.layout(r, 0, true, true)) {
            float[] p = s.p();
            if (s.swims()) p[5] = kind <= IGoByJake.salvagefishing.DiveSpace.COMET ? kind++ : p[5];
            stacks.add(new ItemStack(s.swims() ? swimming[r.nextInt(swimming.length)] : drifting[r.nextInt(drifting.length)]));
            pos.add(p);
        }
        for (IGoByJake.salvagefishing.DiveSpace.Spot s : IGoByJake.salvagefishing.DiveSpace.riders(seed, r, IGoByJake.salvagefishing.DiveSpace.END_STONE)) {
            stacks.add(new ItemStack(Items.NAUTILUS_SHELL));
            pos.add(s.p());
        }
        return new DiveStart(1, seed, theme, new int[8], stacks, pos);
    }

    /** A lava shaft: something on every standing rock, the base table's fish (and one fast one) on the loops. */
    private static DiveStart lavaStart(long seed) {
        DiveCourse course = new DiveCourse(seed, true);
        Random r = new Random(seed);
        Item[] resting = {Items.NAME_TAG, Items.BOW, Items.SADDLE, Items.LEATHER_BOOTS, Items.BOWL};
        List<ItemStack> stacks = new ArrayList<>();
        List<float[]> pos = new ArrayList<>();
        List<float[]> taken = new ArrayList<>();
        for (float[] p : DiveLava.resting(course)) {
            stacks.add(new ItemStack(resting[r.nextInt(resting.length)]));
            pos.add(p);
            taken.add(new float[]{p[0] - 13, p[1] - 13, p[0] + 13, p[1] + 13});
        }
        for (float[] p : DiveLava.loops(course, r, 0, taken, DiveCourse.DEPTH - 75)) {
            boolean fast = r.nextInt(5) == 0;
            p[3] *= fast ? 80 : 30 + r.nextFloat() * 22;
            stacks.add(new ItemStack(fast ? Items.TROPICAL_FISH : r.nextInt(3) == 0 ? Items.COOKED_SALMON : Items.COOKED_COD));
            pos.add(p);
        }
        stacks.add(new ItemStack(Items.ENCHANTED_BOOK));
        pos.add(new float[]{course.floorX(), DiveCourse.DEPTH - 12, 0, 0, 0, 0, 0});
        return new DiveStart(1, seed, "lava", new int[8], stacks, pos);
    }
}
