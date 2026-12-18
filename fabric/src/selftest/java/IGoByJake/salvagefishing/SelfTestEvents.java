package IGoByJake.salvagefishing;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

/** Runs {@link SelfTest} once the server is up. Build-only. */
public final class SelfTestEvents implements ModInitializer {
    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (SelfTest.wanted()) SelfTest.run(server, FakePlayer.get(server.overworld()));
        });
    }
}
