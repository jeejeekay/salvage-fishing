package IGoByJake.salvagefishing.client;

import IGoByJake.salvagefishing.Platform;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Drives {@link Demo}. Build-only. */
@EventBusSubscriber(modid = Platform.MODID, value = Dist.CLIENT)
public final class DemoEvents {
    private DemoEvents() {
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Demo.tick(Minecraft.getInstance().getOverlay() == null);
    }
}
