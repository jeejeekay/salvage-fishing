package IGoByJake.salvagefishing.client;

import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.common.MinecraftForge;

/**
 * {@code /salvagefishing test void} and {@code /salvagefishing test lasso}: client-only commands that open a
 * made-up dive (see {@link TestDives}) for trying a game out without fishing. Nothing reaches the server.
 */
public final class TestCommand {
    private TestCommand() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener((RegisterClientCommandsEvent e) -> e.getDispatcher().register(
                Commands.literal("salvagefishing").then(Commands.literal("test")
                        .then(Commands.literal("void").executes(c -> open("void")))
                        .then(Commands.literal("lasso").executes(c -> open("lasso"))))));
    }

    private static int open(String mode) {
        // On the next pass, not now: the chat screen closes itself (and any screen opened meanwhile) after a command.
        Minecraft.getInstance().tell(() -> ClientDive.open(new DiveScreen(mode)));
        return 1;
    }
}
