package IGoByJake.salvagefishing.client;

import net.fabricmc.api.ClientModInitializer;

/** The part of the mod that only exists on a client (a dedicated server never loads this class). */
public class SalvageFishingClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientNet.register();
        TestCommand.register();
    }
}
