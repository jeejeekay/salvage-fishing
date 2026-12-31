package IGoByJake.salvagefishing.client;

import IGoByJake.salvagefishing.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** The client's side of the dive messages: what to do when the server's arrive, and sending the result back. */
public final class ClientNet {
    private ClientNet() {
    }

    public static void register() {
        // (handlers run on the game's own thread)
        ClientPlayNetworking.registerGlobalReceiver(Net.Start.TYPE, (p, ctx) -> ClientDive.start(p.dive()));
        ClientPlayNetworking.registerGlobalReceiver(Net.End.TYPE, (p, ctx) -> ClientDive.end(p.diveId()));
    }

    public static void sendResult(int id, int kind, int index) {
        ClientPlayNetworking.send(new Net.Result(id, kind, index));
    }
}
