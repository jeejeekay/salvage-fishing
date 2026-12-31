package IGoByJake.salvagefishing;

import net.minecraft.resources.Identifier;

/** Turns {@code "namespace:path"} text into the game's id type (how that is done changed between Minecraft versions). */
public final class Ids {
    private Ids() {
    }

    public static Identifier of(String id) {
        return Identifier.parse(id);
    }
}
