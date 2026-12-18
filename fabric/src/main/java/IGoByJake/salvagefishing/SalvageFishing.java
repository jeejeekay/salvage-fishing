package IGoByJake.salvagefishing;

import IGoByJake.salvagefishing.net.Net;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;

/**
 * Salvage Fishing: casting into a liquid starts a dive. The hook drops down a 2D shaft between rock walls; steer it
 * (A/D, or click and drag) past what you don't want and snag what you do. Everything in the shaft comes from the
 * liquid's fishing loot table (see {@link DivePools}); rarer catches get commoner the deeper you go.
 *
 * <p>This is the Fabric entry point: it only hooks the mod's own classes up to Fabric API's events.
 */
public class SalvageFishing implements ModInitializer {
    @Override
    public void onInitialize() {
        Net.register();
        ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(Ids.of(Platform.MODID + ":pools"), new DivePools.Listener());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            // A player whose game doesn't have the mod (Fabric lets them join) just fishes as usual.
            for (ServerPlayer player : server.getPlayerList().getPlayers()) if (Net.canSend(player)) DiveServer.tick(player);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> DiveServer.logout(handler.player.getUUID()));
    }
}
