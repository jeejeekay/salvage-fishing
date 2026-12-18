package IGoByJake.salvagefishing;

import IGoByJake.salvagefishing.net.Net;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Everything the server side needs that Minecraft or the mod loader spells differently from version to version.
 * The rest of the mod calls these instead of the game directly, so it stays the same on every version.
 * (Fabric, Minecraft 1.21.2 and later.)
 */
public final class Platform {
    public static final String MODID = "salvagefishing";

    private Platform() {
    }

    // ---- ids and registries ----

    static TagKey<Item> itemTag(String id) {
        return TagKey.create(Registries.ITEM, Ids.of(id));
    }

    static TagKey<Fluid> fluidTag(String id) {
        return TagKey.create(Registries.FLUID, Ids.of(id));
    }

    /** The fluid with this id, or null. */
    static Fluid fluid(String id) {
        Fluid f = BuiltInRegistries.FLUID.getValue(Ids.of(id));
        return f == Fluids.EMPTY ? null : f;
    }

    static String entityTypeId(Entity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
    }

    static String dimensionId(ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    static ServerLevel level(ServerPlayer player) {
        return (ServerLevel) player.level();
    }

    // ---- fishing ----

    /** Is this a fishing rod (vanilla's, or a mod's built on it)? */
    static boolean isRod(ItemStack stack) {
        return stack.getItem() instanceof net.minecraft.world.item.FishingRodItem;
    }

    /** Luck of the Sea level. */
    static int luck(ServerPlayer player, ItemStack rod) {
        return EnchantmentHelper.getFishingLuckBonus((ServerLevel) player.level(), rod, player);
    }

    /** Lure level. */
    static int lure(ServerPlayer player, ItemStack rod) {
        // Lure shortens the wait by 5 seconds a level
        return Math.round(EnchantmentHelper.getFishingTimeReduction((ServerLevel) player.level(), rod, player) / 5F);
    }

    // ---- loot ----

    /** The loot table with this id, or {@link LootTable#EMPTY}. */
    static LootTable lootTable(ServerLevel level, String id) {
        return level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, Ids.of(id)));
    }

    /**
     * What a fishing loot table is rolled with. {@code angler} is the player fishing, as the loader passes for
     * normal fishing; null while only sampling what is in the water (the bobber stands in, so nothing that acts
     * on a player runs).
     */
    static LootParams fishingParams(ServerLevel level, Vec3 origin, ItemStack rod, Entity hook, ServerPlayer angler, int luck) {
        return new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, origin)
                .withParameter(LootContextParams.TOOL, rod)
                .withParameter(LootContextParams.THIS_ENTITY, hook)
                .withParameter(LootContextParams.ATTACKING_ENTITY, angler != null ? angler : hook)
                .withLuck(luck)
                .create(LootContextParamSets.FISHING);
    }

    /**
     * Fabric has no loot modifiers to run afterwards: mods there change a table itself as it loads, so what was
     * rolled is already final.
     */
    static ObjectArrayList<ItemStack> modifyLoot(String tableId, ObjectArrayList<ItemStack> loot, LootParams params) {
        return loot;
    }

    /** Fabric has no "item fished" event for other mods to change or cancel a catch: the rod wears by 1, as in vanilla. */
    static int fished(List<ItemStack> loot, FishingHook hook) {
        return 1;
    }

    /** The luck the bobber was cast with, or -1 if it can't be read (see {@link HookFields}). */
    static int hookLuck(FishingHook hook) {
        return HookFields.luck(hook);
    }

    /** The Lure level the bobber was cast with, or -1 if it can't be read. (From 1.21 the bobber holds the ticks Lure takes off the wait: 100 a level.) */
    static int hookLure(FishingHook hook) {
        int ticks = HookFields.lureSpeed(hook);
        return ticks < 0 ? -1 : Math.round(ticks / 100F);
    }

    /** Aquaculture's bait (see the NeoForge versions): there is no Aquaculture for Fabric. */
    static void useBait(ServerPlayer player, ItemStack rod) {
    }


    /** The colour an item is dyed, or -1. */
    static int dyeColor(ItemStack stack) {
        net.minecraft.world.item.component.DyedItemColor dye = stack.get(net.minecraft.core.component.DataComponents.DYED_COLOR);
        return dye == null ? -1 : dye.rgb() & 0xFFFFFF;
    }

    static void wearRod(ServerPlayer player, ItemStack rod, InteractionHand hand, int amount) {
        rod.hurtAndBreak(amount, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
    }

    // ---- network ----

    static void sendStart(ServerPlayer player, DiveStart start) {
        Net.sendStart(player, start);
    }

    static void sendEnd(ServerPlayer player, int id) {
        Net.sendEnd(player, id);
    }
}
