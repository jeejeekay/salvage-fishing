package IGoByJake.salvagefishing.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** Drives {@link Demo}. Build-only. */
public final class DemoEvents implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // on the title screen once loading is over; or, where items only exist inside a world, once in the world
        boolean inWorld = System.getProperty("salvagefishing.demo.world") != null;
        ClientTickEvents.END_CLIENT_TICK.register(mc -> Demo.tick(inWorld ? mc.player != null : mc.getOverlay() == null));
    }
}
