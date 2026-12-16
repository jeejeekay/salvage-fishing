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
 */
public record DiveStart(int id, long seed, String theme, int[] colors, List<ItemStack> stacks, List<float[]> pos) {
    public static final int FIELDS = 7;
}
