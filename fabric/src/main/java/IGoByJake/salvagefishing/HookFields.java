package IGoByJake.salvagefishing;

import net.minecraft.world.entity.projectile.FishingHook;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/**
 * The luck and the lure a bobber was cast with. Vanilla keeps them in two private fields of {@link FishingHook}
 * ({@code luck} and {@code lureSpeed}) with no way to read them, and their names differ by loader and version; but
 * they are the bobber's only two {@code final int} fields, in that order, on every version, so they are found by
 * that. If a version ever has more or fewer, nothing is read and the rod's enchantments are used alone.
 *
 * <p>(Forge 1.20.1 reads them by their SRG names instead, as it did when this was first built and tested.)
 */
final class HookFields {
    private static final Field LUCK, LURE;

    static {
        Field luck = null, lure = null;
        int found = 0;
        try {
            for (Field f : FishingHook.class.getDeclaredFields()) {
                int m = f.getModifiers();
                if (f.getType() != int.class || Modifier.isStatic(m) || !Modifier.isFinal(m)) continue;
                if (found == 0) luck = f;
                else if (found == 1) lure = f;
                found++;
            }
            if (found == 2) {
                luck.setAccessible(true);
                lure.setAccessible(true);
            }
        } catch (RuntimeException e) {
            found = -1;
        }
        if (found != 2) {
            com.mojang.logging.LogUtils.getLogger().warn("Salvage Fishing: can't read a bobber's luck and lure (they come from the rod's enchantments only)");
            luck = lure = null;
        }
        LUCK = luck;
        LURE = lure;
    }

    private HookFields() {
    }

    /** Could the two fields be found? */
    static boolean found() {
        return LUCK != null;
    }

    /** The luck the bobber was cast with, or -1 if it can't be read. */
    static int luck(FishingHook hook) {
        return read(LUCK, hook);
    }

    /**
     * The bobber's {@code lureSpeed}, or -1 if it can't be read. Up to 1.20.6 this is the Lure level; from 1.21 it
     * is how many ticks Lure takes off the wait (100 a level).
     */
    static int lureSpeed(FishingHook hook) {
        return read(LURE, hook);
    }

    private static int read(Field field, FishingHook hook) {
        if (field == null || hook == null) return -1;
        try {
            return field.getInt(hook);
        } catch (IllegalAccessException | RuntimeException e) {
            return -1;
        }
    }
}
