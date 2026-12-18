package IGoByJake.salvagefishing;

import IGoByJake.salvagefishing.net.Net;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;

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
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new Pools());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            // A player whose game doesn't have the mod (Fabric lets them join) just fishes as usual.
            for (ServerPlayer player : server.getPlayerList().getPlayers()) if (Net.canSend(player)) DiveServer.tick(player);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> DiveServer.logout(handler.player.getUUID()));
    }

    /** The pool files' reload listener, with the name Fabric wants every listener to have. */
    private static final class Pools implements SimpleSynchronousResourceReloadListener {
        private final DivePools.Listener pools = new DivePools.Listener();

        @Override
        public ResourceLocation getFabricId() {
            return Ids.of(Platform.MODID + ":pools");
        }

        @Override
        public void onResourceManagerReload(ResourceManager manager) {
            pools.onResourceManagerReload(manager);
        }
    }
}
