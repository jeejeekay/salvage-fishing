package IGoByJake.salvagefishing;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;

/** Build-only: the few things the checks need that this Minecraft version spells its own way. */
public final class TestKit {
    /** What one level of Lure is in a bobber's {@code lureSpeed}: from 1.21, the ticks it takes off the wait. */
    public static final int LURE = 100;

    private TestKit() {
    }

    public static void luckOfTheSea(ServerLevel level, ItemStack stack, int n) {
        stack.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.LUCK_OF_THE_SEA), n);
    }

    public static void lure(ServerLevel level, ItemStack stack, int n) {
        stack.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.LURE), n);
    }
}
