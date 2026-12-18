package IGoByJake.salvagefishing;

import net.minecraft.resources.ResourceLocation;

/** Turns {@code "namespace:path"} text into the game's id type (how that is done changed between Minecraft versions). */
public final class Ids {
    private Ids() {
    }

    public static ResourceLocation of(String id) {
        return ResourceLocation.parse(id);
    }
}
