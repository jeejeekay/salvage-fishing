package IGoByJake.salvagefishing.net;

import IGoByJake.salvagefishing.DiveServer;
import IGoByJake.salvagefishing.DiveStart;
import IGoByJake.salvagefishing.Gear;
import IGoByJake.salvagefishing.Ids;
import IGoByJake.salvagefishing.Platform;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The three messages of a dive (Fabric, Minecraft 1.20.5 and later):
 * server to client "a dive starts" and "the dive was cut short", client to server "how the dive ended".
 *
 * <p>Fabric has no version check for a mod's messages, so the version is part of each message's name: a client
 * with another version of the mod (or without it) doesn't know these names, and the server then leaves that
 * player's fishing alone (see {@link #canSend}).
 */
public final class Net {
    private static final String VERSION = "7"; // as Forge 1.20.1's network version 7 (1.16.0): client and server must lay a dive out the same way

    private Net() {
    }

    /** Server to client: a dive starts. */
    public record Start(DiveStart dive) implements CustomPacketPayload {
        public static final Type<Start> TYPE = new Type<>(Ids.of(Platform.MODID + ":start_" + VERSION));
        public static final StreamCodec<RegistryFriendlyByteBuf, Start> CODEC = StreamCodec.of((buf, p) -> writeStart(buf, p.dive()), buf -> new Start(readStart(buf)));

        @Override
        public Type<Start> type() {
            return TYPE;
        }
    }

    /** Server to client: the dive was cut short (bobber gone, rod put away, too far away). */
    public record End(int diveId) implements CustomPacketPayload {
        public static final Type<End> TYPE = new Type<>(Ids.of(Platform.MODID + ":end_" + VERSION));
        public static final StreamCodec<RegistryFriendlyByteBuf, End> CODEC = StreamCodec.of((buf, p) -> buf.writeVarInt(p.diveId()), buf -> new End(buf.readVarInt()));

        @Override
        public Type<End> type() {
            return TYPE;
        }
    }

    /** Client to server: how the dive ended (see the kinds in {@code Dive}). */
    public record Result(int diveId, int kind, int index) implements CustomPacketPayload {
        public static final Type<Result> TYPE = new Type<>(Ids.of(Platform.MODID + ":result_" + VERSION));
        public static final StreamCodec<RegistryFriendlyByteBuf, Result> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeVarInt(p.diveId());
            buf.writeByte(p.kind());
            buf.writeVarInt(p.index() + 1);
        }, buf -> new Result(buf.readVarInt(), buf.readByte(), buf.readVarInt() - 1));

        @Override
        public Type<Result> type() {
            return TYPE;
        }
    }

    /** Both sides: the messages' names and shapes, and the server's end of them. The client's end is {@code ClientNet}. */
    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(Start.TYPE, Start.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(End.TYPE, End.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Result.TYPE, Result.CODEC);
        // (handlers run on the server's own thread)
        ServerPlayNetworking.registerGlobalReceiver(Result.TYPE, (p, ctx) -> DiveServer.onResult(ctx.player(), p.diveId(), p.kind(), p.index()));
    }

    /** Does this player's game have this version of the mod? */
    public static boolean canSend(ServerPlayer player) {
        return ServerPlayNetworking.canSend(player, Start.TYPE);
    }

    public static void sendStart(ServerPlayer player, DiveStart start) {
        ServerPlayNetworking.send(player, new Start(start));
    }

    public static void sendEnd(ServerPlayer player, int id) {
        ServerPlayNetworking.send(player, new End(id));
    }

    /** Client only. */
    public static void sendResult(int id, int kind, int index) {
        IGoByJake.salvagefishing.client.ClientNet.sendResult(id, kind, index);
    }

    static void writeStart(RegistryFriendlyByteBuf buf, DiveStart p) {
        buf.writeVarInt(p.id());
        buf.writeLong(p.seed());
        buf.writeUtf(p.theme(), 32);
        buf.writeVarIntArray(p.colors());
        buf.writeVarInt(p.stacks().size());
        for (int i = 0; i < p.stacks().size(); i++) {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.stacks().get(i));
            for (float f : p.pos().get(i)) buf.writeFloat(f);
        }
        Gear g = p.gear() == null ? Gear.NONE : p.gear();
        buf.writeFloat(g.sink());
        buf.writeFloat(g.steer());
        buf.writeFloat(g.flow());
        buf.writeFloat(g.reach());
        buf.writeInt(g.lineColor());
    }

    static DiveStart readStart(RegistryFriendlyByteBuf buf) {
        int id = buf.readVarInt();
        long seed = buf.readLong();
        String theme = buf.readUtf(32);
        int[] colors = buf.readVarIntArray(16);
        int n = buf.readVarInt();
        List<ItemStack> stacks = new ArrayList<>(n);
        List<float[]> pos = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            stacks.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
            float[] f = new float[DiveStart.FIELDS];
            for (int k = 0; k < DiveStart.FIELDS; k++) f[k] = buf.readFloat();
            pos.add(f);
        }
        Gear gear = new Gear(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readInt());
        return new DiveStart(id, seed, theme, colors, stacks, pos, gear);
    }
}
