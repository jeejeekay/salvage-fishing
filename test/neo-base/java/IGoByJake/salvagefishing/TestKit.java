package IGoByJake.salvagefishing;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;

/** Build-only: the few things the checks need that this Minecraft version spells its own way. */
public final class TestKit {
    /** What one level of Lure is in a bobber's {@code lureSpeed}. */
    public static final int LURE = 1;

    private TestKit() {
    }

    public static void luckOfTheSea(ServerLevel level, ItemStack stack, int n) {
        stack.enchant(Enchantments.FISHING_LUCK, n);
    }

    public static void lure(ServerLevel level, ItemStack stack, int n) {
        stack.enchant(Enchantments.FISHING_SPEED, n);
    }
}
