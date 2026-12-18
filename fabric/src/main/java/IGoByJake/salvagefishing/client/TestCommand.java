package IGoByJake.salvagefishing.client;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.client.Minecraft;

/**
 * {@code /salvagefishing test void}: a client-only command that opens a
 * made-up dive (see {@link TestDives}) for trying a game out without fishing. Nothing reaches the server.
 */
public final class TestCommand {
    private TestCommand() {
    }

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
                ClientCommandManager.literal("salvagefishing").then(ClientCommandManager.literal("test")
                        .then(ClientCommandManager.literal("void").executes(c -> open("void"))))));
    }

    private static int open(String mode) {
        // Later, not now: the chat screen closes itself (and any screen opened meanwhile) after a command. Asked
        // for from another thread, the game queues it for its next pass (the same on every Minecraft version).
        Minecraft mc = Minecraft.getInstance();
        java.util.concurrent.CompletableFuture.runAsync(() -> mc.execute(() -> ClientDive.open(new DiveScreen(mode))));
        return 1;
    }
}
