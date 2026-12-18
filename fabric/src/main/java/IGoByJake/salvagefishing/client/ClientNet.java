package IGoByJake.salvagefishing.client;

import IGoByJake.salvagefishing.DiveStart;
import IGoByJake.salvagefishing.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.FriendlyByteBuf;

/** The client's side of the dive messages: what to do when the server's arrive, and sending the result back. */
public final class ClientNet {
    private ClientNet() {
    }

    public static void register() {
        // these arrive on the network thread: read there, act on the game's own thread
        ClientPlayNetworking.registerGlobalReceiver(Net.START, (client, handler, buf, sender) -> {
            DiveStart start = Net.readStart(buf);
            client.execute(() -> ClientDive.start(start));
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.END, (client, handler, buf, sender) -> {
            int id = buf.readVarInt();
            client.execute(() -> ClientDive.end(id));
        });
    }

    public static void sendResult(int id, int kind, int index) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(id);
        buf.writeByte(kind);
        buf.writeVarInt(index + 1);
        ClientPlayNetworking.send(Net.RESULT, buf);
    }
}
