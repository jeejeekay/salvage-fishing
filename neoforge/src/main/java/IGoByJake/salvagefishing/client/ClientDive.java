package IGoByJake.salvagefishing.client;

import IGoByJake.salvagefishing.DiveStart;
import net.minecraft.client.Minecraft;

/** Client entry points for the dive messages. */
public final class ClientDive {
    private ClientDive() {
    }

    public static void start(DiveStart start) {
        if (Minecraft.getInstance().player != null) open(new DiveScreen(start));
    }

    static void open(DiveScreen screen) {
        Minecraft.getInstance().gui.setScreen(screen);
    }

    public static void end(int id) {
        if (Minecraft.getInstance().gui.screen() instanceof DiveScreen s && s.dive.id() == id) s.dive.serverEnded();
    }
}
