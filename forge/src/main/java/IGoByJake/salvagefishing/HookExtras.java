package IGoByJake.salvagefishing;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;

/**
 * What another mod's bobber carries besides luck and lure, read by reflection (no compile dependency on that mod).
 *
 * <p>Aquaculture 2 (and the Lava Fishing add-on, whose hooks are Aquaculture hooks): the bobber has public
 * {@code getHook()} and {@code getFishingLine()}; a hook has {@code getWeight()} (light / heavy hooks),
 * {@code getMinCatchable()} / {@code getMaxCatchable()} (the bite window: redstone, soul sand hooks),
 * {@code getDoubleCatchChance()} (double, double obsidian hooks) and {@code getCatchSound()} (note hook). Those are
 * Aquaculture's own (unobfuscated) names. Anything missing reads as "no effect", so any other bobber, or a future
 * Aquaculture that renames something, just plays as a plain rod.
 *
 * <p>How each maps onto a dive (Jake, 2026-12-17: "however we want"; numbers are first guesses to tune):
 * <ul>
 *   <li><b>Weight</b> (horizontal part: heavy 0.6, light 1.5; in normal fishing it shortens or lengthens the
 *       cast). Heavier sinks faster, steers a little slower and is pushed less by lava currents; lighter steers
 *       faster and is pushed more. Heavy: sink x1.3, steer x0.85, currents x0.6. Light: steer x1.3, currents x1.3.</li>
 *   <li><b>Bite window</b> (normally 20-40 ticks to react; redstone 35-70, soul sand 40-70): a longer window makes
 *       snagging more forgiving, reach = sqrt(average window / 30), 1 to 1.4 (redstone x1.32, soul sand x1.35).</li>
 *   <li><b>Fishing line</b> colour (Aquaculture's line is dyeable; undyed it is black): the dive's line is drawn
 *       in it.</li>
 *   <li><b>Double catch</b> and <b>catch sound</b> are used by {@link DiveServer#award}.</li>
 * </ul>
 */
final class HookExtras {
    private HookExtras() {
    }

    /** The bobber's hook object (Aquaculture's {@code Hook}), or null. An empty hook counts as none. */
    static Object hookOf(FishingHook bobber) {
        if (bobber == null) return null;
        Object has = call(bobber, "hasHook");
        if (Boolean.FALSE.equals(has)) return null;
        return call(bobber, "getHook");
    }

    /** The chance of a second catch (Aquaculture's double hooks: 0.10, double obsidian 0.15), or 0. */
    static double doubleChance(FishingHook bobber) {
        Object v = call(hookOf(bobber), "getDoubleCatchChance");
        return v instanceof Number n ? Math.max(0, Math.min(1, n.doubleValue())) : 0;
    }

    /** The hook's own catch sound (Aquaculture's note hook), or null. */
    static SoundEvent catchSound(FishingHook bobber) {
        Object v = call(hookOf(bobber), "getCatchSound");
        return v instanceof SoundEvent s ? s : null;
    }

    /** How the tackle on this bobber changes the dive. */
    static Gear gear(FishingHook bobber) {
        Object hook = hookOf(bobber);
        float sink = 1F, steer = 1F, flow = 1F, reach = 1F;
        if (call(hook, "getWeight") instanceof Vec3 w) {
            float h = clamp((float) w.x, 0.3F, 2F);
            if (h < 1F) {
                sink = 1F + 0.75F * (1F - h);
                steer = 1F - 0.375F * (1F - h);
                flow = h;
            } else if (h > 1F) {
                steer = 1F + 0.6F * (h - 1F);
                flow = 1F + 0.6F * (h - 1F);
            }
        }
        if (call(hook, "getMinCatchable") instanceof Number min && call(hook, "getMaxCatchable") instanceof Number max && max.intValue() > 0) {
            float average = (min.intValue() + max.intValue()) / 2F;
            reach = clamp((float) Math.sqrt(average / 30F), 1F, 1.4F);
        }
        int line = 0;
        if (bobber != null && call(bobber, "getFishingLine") instanceof ItemStack stack && !stack.isEmpty()) {
            // up to 1.20.4 a dyeable item gives its colour itself; from 1.20.5 the dye is a data component, and an
            // undyed line is black (as Aquaculture draws it)
            Object c = call(stack.getItem(), "getColor", stack);
            int dyed = Platform.dyeColor(stack);
            if (c instanceof Integer rgb) line = 0xCC000000 | (rgb & 0xFFFFFF);
            else line = 0xCC000000 | Math.max(0, dyed);
        }
        return new Gear(sink, steer, flow, reach, line);
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : v > hi ? hi : v;
    }

    /** Calls a public no-argument (or one-ItemStack) method by name; null if there is none or it fails. */
    private static Object call(Object target, String name, ItemStack... arg) {
        if (target == null) return null;
        try {
            Method m = arg.length == 0 ? target.getClass().getMethod(name) : target.getClass().getMethod(name, ItemStack.class);
            return m.invoke(target, (Object[]) arg);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }
}
