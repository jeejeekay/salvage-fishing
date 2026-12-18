package IGoByJake.salvagefishing.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Finds the flat picture an item is drawn with, so {@link Gfx} can draw it mirrored (see {@link Gfx#flip()}).
 * How an item's model is asked for its picture is what changes between Minecraft versions; this class is that part.
 */
final class ItemSprites {
    private static final ItemStackRenderState STATE = new ItemStackRenderState();
    private static final RandomSource RANDOM = RandomSource.create(0);

    private ItemSprites() {
    }

    /** The item's picture, or null if it is drawn as a 3D model (a block, say) or has none. */
    static TextureAtlasSprite flat(ItemStack stack) {
        Minecraft mc = Minecraft.getInstance();
        mc.getItemModelResolver().updateForTopItem(STATE, stack, ItemDisplayContext.GUI, mc.level, mc.player, 0);
        if (STATE.isEmpty() || STATE.usesBlockLight()) return null;
        net.minecraft.client.resources.model.sprite.Material.Baked material = STATE.pickParticleMaterial(RANDOM);
        return material == null ? null : material.sprite();
    }
}
