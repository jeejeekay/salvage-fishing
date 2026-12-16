package IGoByJake.salvagefishing;

import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Runs {@link SelfTest} once the server is up. Build-only. */
@Mod.EventBusSubscriber(modid = Platform.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SelfTestEvents {
    private SelfTestEvents() {
    }

    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        if (SelfTest.wanted()) SelfTest.run(event.getServer(), FakePlayerFactory.getMinecraft(event.getServer().overworld()));
    }
}
