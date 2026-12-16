package IGoByJake.salvagefishing;

import IGoByJake.salvagefishing.net.Net;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Salvage Fishing: casting into a liquid starts a dive. The hook drops down a 2D shaft between rock walls; steer it
 * (A/D, or click and drag) past what you don't want and snag what you do. Everything in the shaft comes from the
 * liquid's fishing loot table (see {@link DivePools}); rarer catches get commoner the deeper you go.
 *
 * <p>This is the NeoForge entry point: it only hooks the mod's own classes up to NeoForge's events.
 */
@Mod(Platform.MODID)
public class SalvageFishing {
    public SalvageFishing(IEventBus modBus) {
        modBus.addListener(Net::register);
        NeoForge.EVENT_BUS.addListener((AddServerReloadListenersEvent e) -> e.addListener(Ids.of(Platform.MODID + ":pools"), new DivePools.Listener()));
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer player) DiveServer.tick(player);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> DiveServer.logout(e.getEntity().getUUID()));
    }
}
