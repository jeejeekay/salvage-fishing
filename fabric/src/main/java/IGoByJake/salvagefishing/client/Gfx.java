package IGoByJake.salvagefishing.client;

import IGoByJake.salvagefishing.Ids;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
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
    private final GuiGraphics g;
    private final Font font;

    Gfx(GuiGraphics g, Font font) {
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
        g.pose().pushPose();
    }

    public void pop() {
        g.pose().popPose();
    }

    public void move(float x, float y) {
        g.pose().translate(x, y, 0);
    }

    /** Turns what is drawn next about the current position, clockwise for positive angles (radians). */
    public void turn(float radians) {
        g.pose().mulPose(Axis.ZP.rotation(radians));
    }

    public void scale(float x, float y) {
        g.pose().scale(x, y, 1F);
    }

    /** Mirrors what is drawn next left to right (a half turn about the vertical, so items stay lit and drawn the right way round). */
    public void flip() {
        g.pose().translate(0, 0, 300);
        g.pose().scale(-1F, 1F, -1F);
    }

    /** Draws what comes next above everything drawn so far, items included (until {@link #pop()}). */
    public void above(int z) {
        g.pose().translate(0, 0, z);
    }

    public void item(ItemStack stack, int x, int y) {
        g.renderItem(stack, x, y);
    }

    /** Rows v0..v0+h of a painted texture (all of its width), top left at (x, y). */
    public void baked(Baked tex, int x, int y, int v0, int w, int h) {
        g.blit(RenderType::guiTextured, tex.id(), x, y, 0F, (float) v0, w, h, tex.width(), tex.height());
    }

    /** The 16x16 hook sprite at the current position. */
    public void hook() {
        g.blit(RenderType::guiTextured, HOOK, 0, 0, 0F, 0F, 16, 16, 16, 16);
    }

    /** A piece of the void tile sheet (see {@link VoidTiles}), u, v, w, h in its pixels, drawn with its top-left at 0, 0. */
    public void voidTile(int u, int v, int w, int h) {
        g.blit(RenderType::guiTextured, VOID_TILES, 0, 0, (float) u, (float) v, w, h, VoidTiles.SHEET_W, VoidTiles.SHEET_H);
    }

    /** A piece of the void platform sheet (see {@link PlatformTiles}), u, v, w, h in its pixels, drawn with its top-left at 0, 0. */
    public void platformTile(int u, int v, int w, int h) {
        g.blit(RenderType::guiTextured, VOID_PLATFORMS, 0, 0, (float) u, (float) v, w, h, PlatformTiles.SHEET_W, PlatformTiles.SHEET_H);
    }

    /** A piece of a terrain tile sheet (see {@link TerrainTiles}; the lava one or the water one), u, v, w, h in its pixels, drawn at (x, y). */
    public void terrain(boolean lava, int x, int y, int u, int v, int w, int h) {
        g.blit(RenderType::guiTextured, lava ? TERRAIN_LAVA : TERRAIN_WATER, x, y, (float) u, (float) v, w, h, TerrainTiles.SHEET_W, TerrainTiles.SHEET_H);
    }

    /** Text centred on x, with the usual shadow. */
    public void text(Component text, int centreX, int y, int argb) {
        g.drawCenteredString(font, text, centreX, y, argb);
    }
}
