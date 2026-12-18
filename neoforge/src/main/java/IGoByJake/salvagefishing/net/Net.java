package IGoByJake.salvagefishing.net;

import IGoByJake.salvagefishing.DiveServer;
import IGoByJake.salvagefishing.DiveStart;
import IGoByJake.salvagefishing.Gear;
import IGoByJake.salvagefishing.Ids;
import IGoByJake.salvagefishing.Platform;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.List;

/**
 * The three messages of a dive (NeoForge):
 * server to client "a dive starts" and "the dive was cut short", client to server "how the dive ended".
 * What the client does when the first two arrive is registered in {@code client/ClientNet}.
 */
public final class Net {
    private Net() {
    }

    /** Server to client: a dive starts. */
    public record Start(DiveStart dive) implements CustomPacketPayload {
        public static final Type<Start> TYPE = new Type<>(Ids.of(Platform.MODID + ":start"));
        static final StreamCodec<RegistryFriendlyByteBuf, Start> CODEC = StreamCodec.of((buf, p) -> writeStart(buf, p.dive()), buf -> new Start(readStart(buf)));

        @Override
        public Type<Start> type() {
            return TYPE;
        }
    }

    /** Server to client: the dive was cut short (bobber gone, rod put away, too far away). */
    public record End(int diveId) implements CustomPacketPayload {
        public static final Type<End> TYPE = new Type<>(Ids.of(Platform.MODID + ":end"));
        static final StreamCodec<RegistryFriendlyByteBuf, End> CODEC = StreamCodec.of((buf, p) -> buf.writeVarInt(p.diveId()), buf -> new End(buf.readVarInt()));

        @Override
        public Type<End> type() {
            return TYPE;
        }
    }

    /** Client to server: how the dive ended (see the kinds in {@code Dive}). */
    public record Result(int diveId, int kind, int index) implements CustomPacketPayload {
        public static final Type<Result> TYPE = new Type<>(Ids.of(Platform.MODID + ":result"));
        static final StreamCodec<RegistryFriendlyByteBuf, Result> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeVarInt(p.diveId());
            buf.writeByte(p.kind());
            buf.writeVarInt(p.index() + 1);
        }, buf -> new Result(buf.readVarInt(), buf.readByte(), buf.readVarInt() - 1));

        @Override
        public Type<Result> type() {
            return TYPE;
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("7"); // 7: as Forge 1.20.1's network version 7 (1.16.0): tackle effects, lava paths, ledges and drifting rocks, void dives
        registrar.playToClient(Start.TYPE, Start.CODEC);
        registrar.playToClient(End.TYPE, End.CODEC);
        registrar.playToServer(Result.TYPE, Result.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) DiveServer.onResult(player, p.diveId(), p.kind(), p.index());
        }));
    }

    public static void sendStart(ServerPlayer player, DiveStart start) {
        PacketDistributor.sendToPlayer(player, new Start(start));
    }

    public static void sendEnd(ServerPlayer player, int id) {
        PacketDistributor.sendToPlayer(player, new End(id));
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
