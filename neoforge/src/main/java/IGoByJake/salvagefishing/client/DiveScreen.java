package IGoByJake.salvagefishing.client;

import IGoByJake.salvagefishing.DiveStart;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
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
            if (Minecraft.getInstance().getConnection() != null) ClientNet.sendResult(id, kind, index);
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
    private static int steer(KeyEvent event) {
        Options o = Minecraft.getInstance().options;
        int key = event.key();
        if (key == InputConstants.KEY_UP || o.keyUp.matches(event)) return Dive.KEY_UP;
        if (key == InputConstants.KEY_DOWN || o.keyDown.matches(event)) return Dive.KEY_DOWN;
        if (key == InputConstants.KEY_LEFT || o.keyLeft.matches(event)) return Dive.KEY_LEFT;
        if (key == InputConstants.KEY_RIGHT || o.keyRight.matches(event)) return Dive.KEY_RIGHT;
        return -1;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int k = steer(event);
        if (k < 0) return super.keyPressed(event);
        dive.key(k, true);
        return true;
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        int k = steer(event);
        if (k < 0) return super.keyReleased(event);
        dive.key(k, false);
        return true;
    }

    private static int button(int button) {
        return button == InputConstants.MOUSE_BUTTON_LEFT ? Dive.MOUSE_LEFT : button == InputConstants.MOUSE_BUTTON_RIGHT ? Dive.MOUSE_RIGHT : -1;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int b = button(event.button());
        if (b < 0) return super.mouseClicked(event, doubleClick);
        dive.mouseDown(event.x(), event.y(), b);
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        dive.mouseMoved(event.x(), event.y());
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dive.mouseUp(button(event.button()));
        return true;
    }

    @Override
    public void tick() {
        if (!dive.done()) return;
        if (test != null && !left) ClientDive.open(new DiveScreen(test));
        else Minecraft.getInstance().gui.setScreen(null);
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
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        // nothing behind the dive: the world stays in view round it
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        dive.frame(new Gfx(g, this.font), this.width, this.height);
    }
}
