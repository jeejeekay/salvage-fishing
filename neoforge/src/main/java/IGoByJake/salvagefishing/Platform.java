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
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;

import java.util.List;

/**
 * Everything the server side needs that Minecraft or the mod loader spells differently from version to version.
 * The rest of the mod calls these instead of the game directly, so it stays the same on every version.
 * (NeoForge, Minecraft 1.21.2 and later.)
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

    /** Is this something that casts like a fishing rod (vanilla's, or a mod's)? */
    static boolean isRod(ItemStack stack) {
        return stack.canPerformAction(ItemAbilities.FISHING_ROD_CAST);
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

    /** The Lure level the bobber was cast with, or -1 if it can't be read. (From 1.21 the bobber holds the ticks Lure takes off the wait: 100 a level.) */
    static int hookLure(FishingHook hook) {
        int ticks = HookFields.lureSpeed(hook);
        return ticks < 0 ? -1 : Math.round(ticks / 100F);
    }

    /**
     * Aquaculture keeps its bait in slot 1 of the rod's inventory (a data component, {@code aquaculture:rod_inventory})
     * and uses one, or one durability, per catch, in its bobber's reel-in code, which a dive skips; so it is done
     * here, the way Aquaculture does it. Only for Aquaculture's rods (found by their namespace; no compile
     * dependency), and not in creative.
     */
    static void useBait(ServerPlayer player, ItemStack rod) {
        if (player.isCreative() || rod.isEmpty()) return;
        if (!"aquaculture".equals(BuiltInRegistries.ITEM.getKey(rod.getItem()).getNamespace())) return;
        Object type = BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(Ids.of("aquaculture:rod_inventory"));
        if (!(type instanceof net.minecraft.core.component.DataComponentType<?> any)) return;
        if (!(rod.get(any) instanceof net.minecraft.world.item.component.ItemContainerContents box)) return;
        // Every slot in order, empty ones too, each a copy. Slot access is the loader's addition to this class
        // (what Aquaculture itself uses), found by name: where a version doesn't have it, bait is left alone.
        java.util.List<ItemStack> items = new java.util.ArrayList<>();
        try {
            int slots = (Integer) box.getClass().getMethod("getSlots").invoke(box);
            java.lang.reflect.Method get = box.getClass().getMethod("getStackInSlot", int.class);
            for (int i = 0; i < slots; i++) items.add(((ItemStack) get.invoke(box, i)).copy());
        } catch (ReflectiveOperationException | RuntimeException e) {
            return;
        }
        if (items.size() < 2) return;
        ItemStack bait = items.get(1);
        if (bait.isEmpty()) return;
        if (!damageBait(bait)) {
            if (bait.isDamageableItem()) bait.hurtAndBreak(1, (ServerLevel) player.level(), null, item -> bait.shrink(1));
            else bait.shrink(1);
        }
        @SuppressWarnings("unchecked")
        net.minecraft.core.component.DataComponentType<net.minecraft.world.item.component.ItemContainerContents> typed =
                (net.minecraft.core.component.DataComponentType<net.minecraft.world.item.component.ItemContainerContents>) any;
        rod.set(typed, net.minecraft.world.item.component.ItemContainerContents.fromItems(items));
    }

    /** Newer Aquaculture bait counts its own uses ({@code BaitItem.damageBait}): true if this bait did. */
    private static boolean damageBait(ItemStack bait) {
        try {
            bait.getItem().getClass().getMethod("damageBait", ItemStack.class).invoke(bait.getItem(), bait);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return false;
        }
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
