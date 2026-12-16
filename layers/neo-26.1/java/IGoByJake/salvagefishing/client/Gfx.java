package IGoByJake.salvagefishing.client;

import IGoByJake.salvagefishing.Ids;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * The few drawing operations a dive needs, on top of this Minecraft version's GUI drawing. {@link Dive} only
 * draws through this class, so it doesn't change when Minecraft's drawing code does. Colours are 0xAARRGGBB.
 */
public final class Gfx {
    private static final ResourceLocation HOOK = Ids.of("salvagefishing:textures/gui/hook.png");
    private final GuiGraphicsExtractor g;
    private final Font font;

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
    }

    public void pop() {
        g.pose().popMatrix();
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

    /** Mirrors what is drawn next left to right. */
    public void flip() {
        g.pose().scale(-1F, 1F);
    }

    /** Draws what comes next above everything drawn so far, items included. (This version draws in the order asked, so there is nothing to do.) */
    public void above(int z) {
    }

    public void item(ItemStack stack, int x, int y) {
        g.item(stack, x, y);
    }

    /** Rows v0..v0+h of a painted texture (all of its width), top left at (x, y). */
    public void baked(Baked tex, int x, int y, int v0, int w, int h) {
        g.blit(RenderPipelines.GUI_TEXTURED, tex.id(), x, y, 0F, (float) v0, w, h, tex.width(), tex.height());
    }

    /** The 16x16 hook sprite at the current position. */
    public void hook() {
        g.blit(RenderPipelines.GUI_TEXTURED, HOOK, 0, 0, 0F, 0F, 16, 16, 16, 16);
    }

    /** Text centred on x, with the usual shadow. */
    public void text(Component text, int centreX, int y, int argb) {
        g.centeredText(font, text, centreX, y, argb);
    }
}
