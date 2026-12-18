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
        stack.enchant(Enchantments.LUCK_OF_THE_SEA, n);
    }

    public static void lure(ServerLevel level, ItemStack stack, int n) {
        stack.enchant(Enchantments.LURE, n);
    }

    /** A bobber cast by this player with this luck and lure speed. */
    public static net.minecraft.world.entity.projectile.FishingHook cast(net.minecraft.server.level.ServerPlayer angler, ServerLevel level, int luck, int lureSpeed) {
        return new net.minecraft.world.entity.projectile.FishingHook(angler, level, luck, lureSpeed);
    }

    /** The stack, dyed this colour. */
    public static ItemStack dyed(ItemStack stack, int rgb) {
        stack.set(net.minecraft.core.component.DataComponents.DYED_COLOR, net.minecraft.world.item.component.DyedItemColor.CODEC
                .parse(com.mojang.serialization.JsonOps.INSTANCE, new com.google.gson.JsonPrimitive(rgb)).getOrThrow());
        return stack;
    }
}
