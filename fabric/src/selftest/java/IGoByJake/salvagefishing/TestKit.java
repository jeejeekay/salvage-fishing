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

    /**
     * A bobber cast by this player with this luck and lure speed. (In 1.21.2 and 1.21.3 the bobber also takes the
     * rod it was cast from, so the constructor is found by its shape.)
     */
    public static net.minecraft.world.entity.projectile.FishingHook cast(net.minecraft.server.level.ServerPlayer angler, ServerLevel level, int luck, int lureSpeed) {
        try {
            for (java.lang.reflect.Constructor<?> c : net.minecraft.world.entity.projectile.FishingHook.class.getConstructors()) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length < 4 || !p[0].isAssignableFrom(angler.getClass()) || p[2] != int.class || p[3] != int.class) continue;
                if (p.length == 4) return (net.minecraft.world.entity.projectile.FishingHook) c.newInstance(angler, level, luck, lureSpeed);
                if (p.length == 5 && p[4] == ItemStack.class) return (net.minecraft.world.entity.projectile.FishingHook) c.newInstance(angler, level, luck, lureSpeed, new ItemStack(net.minecraft.world.item.Items.FISHING_ROD));
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        throw new IllegalStateException("no bobber constructor found");
    }

    /** The stack, dyed this colour. */
    public static ItemStack dyed(ItemStack stack, int rgb) {
        stack.set(net.minecraft.core.component.DataComponents.DYED_COLOR, net.minecraft.world.item.component.DyedItemColor.CODEC
                .parse(com.mojang.serialization.JsonOps.INSTANCE, new com.google.gson.JsonPrimitive(rgb)).getOrThrow());
        return stack;
    }
}
