package IGoByJake.salvagefishing.client;

import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * {@code /salvagefishing test void}: a client-only command that opens a
 * made-up dive (see {@link TestDives}) for trying a game out without fishing. Nothing reaches the server.
 */
public final class TestCommand {
    private TestCommand() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterClientCommandsEvent e) -> e.getDispatcher().register(
                Commands.literal("salvagefishing").then(Commands.literal("test")
                        .then(Commands.literal("void").executes(c -> open("void"))))));
    }

    private static int open(String mode) {
        // Later, not now: the chat screen closes itself (and any screen opened meanwhile) after a command. Asked
        // for from another thread, the game queues it for its next pass (the same on every Minecraft version).
        Minecraft mc = Minecraft.getInstance();
        java.util.concurrent.CompletableFuture.runAsync(() -> mc.execute(() -> ClientDive.open(new DiveScreen(mode))));
        return 1;
    }
}
