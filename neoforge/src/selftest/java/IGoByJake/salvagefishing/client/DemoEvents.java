package IGoByJake.salvagefishing.client;

import IGoByJake.salvagefishing.Platform;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.event.TickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

/** Drives {@link Demo}. Build-only. */
@Mod.EventBusSubscriber(modid = Platform.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DemoEvents {
    private DemoEvents() {
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) Demo.tick(Minecraft.getInstance().getOverlay() == null);
    }
}
