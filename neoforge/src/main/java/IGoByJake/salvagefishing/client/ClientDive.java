package IGoByJake.salvagefishing.client;

import IGoByJake.salvagefishing.DiveStart;
import net.minecraft.client.Minecraft;

/** Client entry points for the dive messages. */
public final class ClientDive {
    private ClientDive() {
    }

    public static void start(DiveStart start) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.setScreen(new DiveScreen(start));
    }

    public static void end(int id) {
        if (Minecraft.getInstance().screen instanceof DiveScreen s && s.dive.id() == id) s.dive.serverEnded();
    }
}
