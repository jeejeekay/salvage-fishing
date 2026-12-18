package IGoByJake.salvagefishing.client;

import IGoByJake.salvagefishing.DiveStart;
import IGoByJake.salvagefishing.net.Net;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The game's screen for a dive. All it does is pass keys, the mouse and each frame on to {@link Dive}, which is
 * the same on every Minecraft version; this class is the part that follows the version's screen and input code.
 */
public class DiveScreen extends Screen {
    final Dive dive;
    /** A test dive's mode (see {@link TestDives}), or null for a real dive. */
    private final String test;
    private boolean left;

    public DiveScreen(DiveStart start) {
        super(Component.translatable("salvagefishing.title"));
        this.test = null;
        this.dive = new Dive(start, (id, kind, index) -> {
            if (Minecraft.getInstance().getConnection() != null) Net.sendResult(id, kind, index);
        });
    }

    /** A test dive: made up here, nothing sent to the server. When it ends another starts, until Esc. */
    public DiveScreen(String testMode) {
        super(Component.translatable("salvagefishing.title"));
        this.test = testMode;
        this.dive = new Dive(TestDives.start(testMode, System.nanoTime()), (id, kind, index) -> { });
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Which steering key this is (the movement keys or the arrows), or -1. */
    private static int steer(int key, int scan) {
        Options o = Minecraft.getInstance().options;
        if (key == InputConstants.KEY_UP || o.keyUp.matches(key, scan)) return Dive.KEY_UP;
        if (key == InputConstants.KEY_DOWN || o.keyDown.matches(key, scan)) return Dive.KEY_DOWN;
        if (key == InputConstants.KEY_LEFT || o.keyLeft.matches(key, scan)) return Dive.KEY_LEFT;
        if (key == InputConstants.KEY_RIGHT || o.keyRight.matches(key, scan)) return Dive.KEY_RIGHT;
        return -1;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        int k = steer(key, scan);
        if (k < 0) return super.keyPressed(key, scan, mods);
        dive.key(k, true);
        return true;
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        int k = steer(key, scan);
        if (k < 0) return super.keyReleased(key, scan, mods);
        dive.key(k, false);
        return true;
    }

    private static int button(int button) {
        return button == InputConstants.MOUSE_BUTTON_LEFT ? Dive.MOUSE_LEFT : button == InputConstants.MOUSE_BUTTON_RIGHT ? Dive.MOUSE_RIGHT : -1;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        int b = button(button);
        if (b < 0) return super.mouseClicked(x, y, button);
        dive.mouseDown(x, y, b);
        return true;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        dive.mouseMoved(x, y);
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        dive.mouseUp(button(button));
        return true;
    }

    @Override
    public void tick() {
        if (!dive.done()) return;
        if (test != null && !left) ClientDive.open(new DiveScreen(test));
        else Minecraft.getInstance().setScreen(null);
    }

    @Override
    public void onClose() {
        left = true;
        dive.close();
        super.onClose();
    }

    @Override
    public void removed() {
        dive.release();
        super.removed();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        // nothing behind the dive: the world stays in view round it
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        dive.frame(new Gfx(g, this.font), this.width, this.height);
    }
}
