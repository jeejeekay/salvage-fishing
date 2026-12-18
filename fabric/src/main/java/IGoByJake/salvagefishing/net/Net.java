package IGoByJake.salvagefishing.net;

import IGoByJake.salvagefishing.DiveServer;
import IGoByJake.salvagefishing.DiveStart;
import IGoByJake.salvagefishing.Gear;
import IGoByJake.salvagefishing.Ids;
import IGoByJake.salvagefishing.Platform;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The three messages of a dive (Fabric, Minecraft 1.20 to 1.20.4):
 * server to client "a dive starts" and "the dive was cut short", client to server "how the dive ended".
 *
 * <p>Fabric has no version check for a mod's messages, so the version is part of each message's name: a client
 * with another version of the mod (or without it) doesn't know these names, and the server then leaves that
 * player's fishing alone (see {@link #canSend}).
 */
public final class Net {
    private static final String VERSION = "7"; // as Forge 1.20.1's network version 7 (1.16.0): client and server must lay a dive out the same way
    public static final ResourceLocation START = Ids.of(Platform.MODID + ":start_" + VERSION);
    public static final ResourceLocation END = Ids.of(Platform.MODID + ":end_" + VERSION);
    public static final ResourceLocation RESULT = Ids.of(Platform.MODID + ":result_" + VERSION);

    private Net() {
    }

    /** Both sides: the server's end of the messages. The client's end is {@code ClientNet}. */
    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(RESULT, (server, player, handler, buf, sender) -> {
            int id = buf.readVarInt(), kind = buf.readByte(), index = buf.readVarInt() - 1;
            server.execute(() -> DiveServer.onResult(player, id, kind, index));
        });
    }

    /** Does this player's game have this version of the mod? */
    public static boolean canSend(ServerPlayer player) {
        return ServerPlayNetworking.canSend(player, START);
    }

    public static void sendStart(ServerPlayer player, DiveStart start) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        writeStart(buf, start);
        ServerPlayNetworking.send(player, START, buf);
    }

    public static void sendEnd(ServerPlayer player, int id) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(id);
        ServerPlayNetworking.send(player, END, buf);
    }

    /** Client only. */
    public static void sendResult(int id, int kind, int index) {
        IGoByJake.salvagefishing.client.ClientNet.sendResult(id, kind, index);
    }

    public static void writeStart(FriendlyByteBuf buf, DiveStart p) {
        buf.writeVarInt(p.id());
        buf.writeLong(p.seed());
        buf.writeUtf(p.theme(), 32);
        buf.writeVarIntArray(p.colors());
        buf.writeVarInt(p.stacks().size());
        for (int i = 0; i < p.stacks().size(); i++) {
            buf.writeItem(p.stacks().get(i));
            for (float f : p.pos().get(i)) buf.writeFloat(f);
        }
        Gear g = p.gear() == null ? Gear.NONE : p.gear();
        buf.writeFloat(g.sink());
        buf.writeFloat(g.steer());
        buf.writeFloat(g.flow());
        buf.writeFloat(g.reach());
        buf.writeInt(g.lineColor());
    }

    public static DiveStart readStart(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        long seed = buf.readLong();
        String theme = buf.readUtf(32);
        int[] colors = buf.readVarIntArray(16);
        int n = buf.readVarInt();
        List<ItemStack> stacks = new ArrayList<>(n);
        List<float[]> pos = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            stacks.add(buf.readItem());
            float[] f = new float[DiveStart.FIELDS];
            for (int k = 0; k < DiveStart.FIELDS; k++) f[k] = buf.readFloat();
            pos.add(f);
        }
        Gear gear = new Gear(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readInt());
        return new DiveStart(id, seed, theme, colors, stacks, pos, gear);
    }
}
