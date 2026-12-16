package IGoByJake.salvagefishing.client;

import IGoByJake.salvagefishing.net.Net;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/** The client's side of the dive messages: what to do when the server's arrive, and sending the result back. */
public final class ClientNet {
    private ClientNet() {
    }

    public static void register(RegisterClientPayloadHandlersEvent event) {
        event.register(Net.Start.TYPE, (p, ctx) -> ClientDive.start(p.dive()));
        event.register(Net.End.TYPE, (p, ctx) -> ClientDive.end(p.diveId()));
    }

    public static void sendResult(int id, int kind, int index) {
        ClientPacketDistributor.sendToServer(new Net.Result(id, kind, index));
    }
}
