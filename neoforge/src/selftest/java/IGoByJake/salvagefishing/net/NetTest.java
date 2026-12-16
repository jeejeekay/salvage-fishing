package IGoByJake.salvagefishing.net;

import IGoByJake.salvagefishing.DiveStart;
import io.netty.buffer.Unpooled;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.MinecraftServer;

/** Build-only: sends a start message through this version's network encoding and back. */
public final class NetTest {
    private NetTest() {
    }

    public static DiveStart roundTrip(DiveStart start, MinecraftServer server) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());
        Net.Start.CODEC.encode(buf, new Net.Start(start));
        return Net.Start.CODEC.decode(buf).dive();
    }
}
