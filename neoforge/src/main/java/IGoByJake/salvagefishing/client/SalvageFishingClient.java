package IGoByJake.salvagefishing.client;

import IGoByJake.salvagefishing.Platform;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

/** The part of the mod that only exists on a client (a dedicated server never loads this class). */
@Mod(value = Platform.MODID, dist = Dist.CLIENT)
public class SalvageFishingClient {
    public SalvageFishingClient() {
        TestCommand.register();
    }
}
