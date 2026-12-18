package IGoByJake.salvagefishing;

import IGoByJake.salvagefishing.net.Net;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.ToolActions;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;

import java.util.List;

/**
 * Everything the server side needs that Minecraft or the mod loader spells differently from version to version.
 * The rest of the mod calls these instead of the game directly, so it stays the same on every version.
 * (NeoForge, Minecraft 1.20.4.)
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
        Fluid f = BuiltInRegistries.FLUID.get(Ids.of(id));
        return f == Fluids.EMPTY ? null : f;
    }

    static String entityTypeId(Entity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
    }

    static String dimensionId(ServerLevel level) {
        return level.dimension().location().toString();
    }

    static ServerLevel level(ServerPlayer player) {
        return (ServerLevel) player.level();
    }

    // ---- fishing ----

    /** Is this something that casts like a fishing rod (vanilla's, or a mod's)? */
    static boolean isRod(ItemStack stack) {
        return stack.canPerformAction(ToolActions.FISHING_ROD_CAST);
    }

    /** Luck of the Sea level. */
    static int luck(ServerPlayer player, ItemStack rod) {
        return EnchantmentHelper.getFishingLuckBonus(rod);
    }

    /** Lure level. */
    static int lure(ServerPlayer player, ItemStack rod) {
        return EnchantmentHelper.getFishingSpeedBonus(rod);
    }

    // ---- loot ----

    /** The loot table with this id, or {@link LootTable#EMPTY}. */
    static LootTable lootTable(ServerLevel level, String id) {
        return level.getServer().getLootData().getLootTable(Ids.of(id));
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
                .withParameter(LootContextParams.KILLER_ENTITY, angler != null ? angler : hook)
                .withLuck(luck)
                .create(LootContextParamSets.FISHING);
    }

    /** Runs the loader's global loot modifiers over {@code loot} as if it had come from table {@code tableId}. */
    static ObjectArrayList<ItemStack> modifyLoot(String tableId, ObjectArrayList<ItemStack> loot, LootParams params) {
        LootContext ctx = new LootContext.Builder(params).create(java.util.Optional.empty());
        return CommonHooks.modifyLoot(Ids.of(tableId), loot, ctx);
    }

    /** Fires the loader's "item fished" event. Returns the rod damage it asks for; if a mod cancelled the catch, -1 minus that damage. */
    static int fished(List<ItemStack> loot, FishingHook hook) {
        ItemFishedEvent event = new ItemFishedEvent(loot, 1, hook);
        NeoForge.EVENT_BUS.post(event);
        return event.isCanceled() ? -1 - Math.max(0, event.getRodDamage()) : event.getRodDamage();
    }

    /** The luck the bobber was cast with, or -1 if it can't be read (see {@link HookFields}). */
    static int hookLuck(FishingHook hook) {
        return HookFields.luck(hook);
    }

    /** The Lure level the bobber was cast with, or -1 if it can't be read. */
    static int hookLure(FishingHook hook) {
        return HookFields.lureSpeed(hook);
    }

    /**
     * Aquaculture keeps its bait in slot 1 of the rod's own inventory and uses one durability per catch, in its
     * bobber's reel-in code, which a dive skips; so it is done here, the way Aquaculture for 1.20.4 does it. Only
     * for Aquaculture's rods (found by their namespace; no compile dependency), and not in creative.
     */
    static void useBait(ServerPlayer player, ItemStack rod) {
        if (player.isCreative() || rod.isEmpty()) return;
        if (!"aquaculture".equals(BuiltInRegistries.ITEM.getKey(rod.getItem()).getNamespace())) return;
        if (!(rod.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM) instanceof net.neoforged.neoforge.items.ItemStackHandler items) || items.getSlots() < 2) return;
        net.minecraft.nbt.CompoundTag tag = rod.getTag();
        if (tag != null && tag.contains("Inventory")) items.deserializeNBT(tag.getCompound("Inventory"));
        ItemStack bait = items.getStackInSlot(1).copy();
        if (bait.isEmpty()) return;
        if (bait.hurt(1, player.getRandom(), null)) bait.shrink(1);
        items.setStackInSlot(1, bait);
    }

    /** The colour an item is dyed, or -1. (On this version a dyed item says so itself: see {@code HookExtras}.) */
    static int dyeColor(ItemStack stack) {
        return -1;
    }

    static void wearRod(ServerPlayer player, ItemStack rod, InteractionHand hand, int amount) {
        rod.hurtAndBreak(amount, player, p -> p.broadcastBreakEvent(hand));
    }

    // ---- network ----

    static void sendStart(ServerPlayer player, DiveStart start) {
        Net.sendStart(player, start);
    }

    static void sendEnd(ServerPlayer player, int id) {
        Net.sendEnd(player, id);
    }
}
