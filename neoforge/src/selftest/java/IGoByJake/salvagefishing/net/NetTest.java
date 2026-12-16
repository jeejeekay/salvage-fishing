package IGoByJake.salvagefishing.net;

import IGoByJake.salvagefishing.DiveStart;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;

/** Build-only: sends a start message through this version's network encoding and back. */
public final class NetTest {
    private NetTest() {
    }

    public static DiveStart roundTrip(DiveStart start, MinecraftServer server) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        Net.writeStart(buf, start);
        return Net.readStart(buf);
    }
}
