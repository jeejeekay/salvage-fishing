package IGoByJake.salvagefishing;

import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * What the server tells the client when a dive starts: the shaft's seed (the walls are built from it on both
 * sides), its look, and what's down there.
 *
 * <p>{@code pos} has one entry per stack, {@link #FIELDS} numbers each: centre x, y, swim range, swim speed,
 * phase (0..1), how it moves (0 still, 1 back and forth, 2 round a square), and the square's half height (for one
 * sitting still: 1 = it faces right).
 *
 * <p>In a lava dive (the theme is {@code lava}: the theme also says how the dive is laid out and played) fish move
 * the kinds in {@link DivePath}: 3 round a rounded triangle, 4 along a zig-zag and back, 5 round a standing rock,
 * 6 round a meandering loop (made from the entry's own numbers). For those the swim range
 * and half height are the loop's half width and half height (a negative half height turns a triangle point down),
 * and a negative speed means the other way round.
 *
 * <p>{@code gear}: how the player's tackle changes the dive (see {@link Gear}).
 */
public record DiveStart(int id, long seed, String theme, int[] colors, List<ItemStack> stacks, List<float[]> pos, Gear gear) {
    public static final int FIELDS = 7;

    /** A dive with no tackle effects. */
    public DiveStart(int id, long seed, String theme, int[] colors, List<ItemStack> stacks, List<float[]> pos) {
        this(id, seed, theme, colors, stacks, pos, Gear.NONE);
    }

    public DiveStart withGear(Gear gear) {
        return new DiveStart(id, seed, theme, colors, stacks, pos, gear == null ? Gear.NONE : gear);
    }
}
