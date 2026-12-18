package IGoByJake.salvagefishing.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** Drives {@link Demo}. Build-only. (From 26.1 items only exist inside a world, so the dive is played there.) */
public final class DemoEvents implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> Demo.tick(mc.player != null));
    }
}
