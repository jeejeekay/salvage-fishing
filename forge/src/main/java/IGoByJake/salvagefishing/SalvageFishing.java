package IGoByJake.salvagefishing;

import IGoByJake.salvagefishing.net.Net;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Salvage Fishing: casting into a liquid starts a dive. The hook drops down a 2D shaft between rock walls; steer it
 * (A/D, or click and drag) past what you don't want and snag what you do. Everything in the shaft comes from the
 * liquid's fishing loot table (see {@link DivePools}); rarer catches get commoner the deeper you go.
 *
 * <p>This is the Forge 1.20.1 entry point: it only hooks the mod's own classes up to Forge's events.
 */
@Mod(Platform.MODID)
public class SalvageFishing {
    public SalvageFishing() {
        Net.register();
        MinecraftForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new DivePools.Listener()));
        MinecraftForge.EVENT_BUS.addListener((TickEvent.PlayerTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END && e.player instanceof ServerPlayer player) DiveServer.tick(player);
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> DiveServer.logout(e.getEntity().getUUID()));
        // The test command (a client command): only on a client, and only named here, so a server never loads it.
        if (net.minecraftforge.fml.loading.FMLEnvironment.dist == net.minecraftforge.api.distmarker.Dist.CLIENT) ClientOnly.register();
    }

    /** Kept apart so that a dedicated server never touches a client class. */
    private static final class ClientOnly {
        static void register() {
            IGoByJake.salvagefishing.client.TestCommand.register();
        }
    }
}
