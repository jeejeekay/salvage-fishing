package IGoByJake.salvagefishing.client;

import IGoByJake.salvagefishing.Ids;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * The few drawing operations a dive needs, on top of this Minecraft version's GUI drawing. {@link Dive} only
 * draws through this class, so it doesn't change when Minecraft's drawing code does. Colours are 0xAARRGGBB.
 */
public final class Gfx {
    private static final ResourceLocation HOOK = Ids.of("salvagefishing:textures/gui/hook.png");
    private static final ResourceLocation VOID_TILES = Ids.of("salvagefishing:textures/gui/void_meteors.png");
    private static final ResourceLocation VOID_PLATFORMS = Ids.of("salvagefishing:textures/gui/void_platforms.png");
    private static final ResourceLocation TERRAIN_WATER = Ids.of("salvagefishing:textures/gui/terrain_water.png");
    private static final ResourceLocation TERRAIN_LAVA = Ids.of("salvagefishing:textures/gui/terrain_lava.png");
    private final GuiGraphicsExtractor g;
    private final Font font;
    /** Is what is drawn next mirrored (see {@link #flip()})? Remembered and put back by push and pop. */
    private boolean mirrored;
    private final java.util.ArrayDeque<Boolean> mirroredBefore = new java.util.ArrayDeque<>();

    Gfx(GuiGraphicsExtractor g, Font font) {
        this.g = g;
        this.font = font;
    }

    /** Only draw inside this box until {@link #unclip()}. */
    public void clip(int x0, int y0, int x1, int y1) {
        g.enableScissor(x0, y0, x1, y1);
    }

    public void unclip() {
        g.disableScissor();
    }

    public void fill(int x0, int y0, int x1, int y1, int argb) {
        g.fill(x0, y0, x1, y1, argb);
    }

    /** Remembers the current position, turn and scale until {@link #pop()}. */
    public void push() {
        g.pose().pushMatrix();
        mirroredBefore.push(mirrored);
    }

    public void pop() {
        g.pose().popMatrix();
        mirrored = mirroredBefore.pop();
    }

    public void move(float x, float y) {
        g.pose().translate(x, y);
    }

    /** Turns what is drawn next about the current position, clockwise for positive angles (radians). */
    public void turn(float radians) {
        g.pose().rotate(radians);
    }

    public void scale(float x, float y) {
        g.pose().scale(x, y);
    }

    /**
     * Mirrors the item drawn next left to right (until {@link #pop()}).
     *
     * <p>This version can't do that by turning the drawing itself round: it only draws the front of a flat shape,
     * and a mirrored one shows its back, so it would not be drawn at all. A flat item's picture is drawn with its
     * left and right swapped instead (see {@link #item}).
     */
    public void flip() {
        mirrored = !mirrored;
    }

    /** Draws what comes next above everything drawn so far, items included. (This version draws in the order asked, so there is nothing to do.) */
    public void above(int z) {
    }

    public void item(ItemStack stack, int x, int y) {
        TextureAtlasSprite sprite = mirrored ? ItemSprites.flat(stack) : null;
        if (sprite == null) {
            // not mirrored, or a 3D model: those are drawn as they are (they are not things that swim)
            g.item(stack, x, y);
            return;
        }
        // The picture with its left and right edges swapped. The corners are given so that the call reads the same
        // whichever order this version takes them in (x0, y0, x1, y1 or x0, x1, y0, y1): -16, 0, 0, 16.
        g.pose().pushMatrix();
        g.pose().translate(x + 16, y);
        g.blit(sprite.atlasLocation(), -16, 0, 0, 16, sprite.getU1(), sprite.getU0(), sprite.getV0(), sprite.getV1());
        g.pose().popMatrix();
    }

    /** Rows v0..v0+h of a painted texture (all of its width), top left at (x, y). */
    public void baked(Baked tex, int x, int y, int v0, int w, int h) {
        g.blit(RenderPipelines.GUI_TEXTURED, tex.id(), x, y, 0F, (float) v0, w, h, tex.width(), tex.height());
    }

    /** The 16x16 hook sprite at the current position. */
    public void hook() {
        g.blit(RenderPipelines.GUI_TEXTURED, HOOK, 0, 0, 0F, 0F, 16, 16, 16, 16);
    }

    /** A piece of the void tile sheet (see {@link VoidTiles}), u, v, w, h in its pixels, drawn with its top-left at 0, 0. */
    public void voidTile(int u, int v, int w, int h) {
        g.blit(RenderPipelines.GUI_TEXTURED, VOID_TILES, 0, 0, (float) u, (float) v, w, h, VoidTiles.SHEET_W, VoidTiles.SHEET_H);
    }

    /** A piece of the void platform sheet (see {@link PlatformTiles}), u, v, w, h in its pixels, drawn with its top-left at 0, 0. */
    public void platformTile(int u, int v, int w, int h) {
        g.blit(RenderPipelines.GUI_TEXTURED, VOID_PLATFORMS, 0, 0, (float) u, (float) v, w, h, PlatformTiles.SHEET_W, PlatformTiles.SHEET_H);
    }

    /** A piece of a terrain tile sheet (see {@link TerrainTiles}; the lava one or the water one), u, v, w, h in its pixels, drawn at (x, y). */
    public void terrain(boolean lava, int x, int y, int u, int v, int w, int h) {
        g.blit(RenderPipelines.GUI_TEXTURED, lava ? TERRAIN_LAVA : TERRAIN_WATER, x, y, (float) u, (float) v, w, h, TerrainTiles.SHEET_W, TerrainTiles.SHEET_H);
    }

    /** Text centred on x, with the usual shadow. */
    public void text(Component text, int centreX, int y, int argb) {
        g.centeredText(font, text, centreX, y, argb);
    }
}
