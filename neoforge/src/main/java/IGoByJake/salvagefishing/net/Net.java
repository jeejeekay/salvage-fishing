package IGoByJake.salvagefishing.net;

import IGoByJake.salvagefishing.DiveServer;
import IGoByJake.salvagefishing.DiveStart;
import IGoByJake.salvagefishing.Gear;
import IGoByJake.salvagefishing.Ids;
import IGoByJake.salvagefishing.Platform;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlerEvent;
import net.neoforged.neoforge.network.registration.IPayloadRegistrar;

import java.util.ArrayList;
import java.util.List;

/**
 * The three messages of a dive (NeoForge, Minecraft 1.20.4):
 * server to client "a dive starts" and "the dive was cut short", client to server "how the dive ended".
 */
public final class Net {
    private Net() {
    }

    /** Server to client: a dive starts. */
    record Start(DiveStart dive) implements CustomPacketPayload {
        static final ResourceLocation ID = Ids.of(Platform.MODID + ":start");

        @Override
        public void write(FriendlyByteBuf buf) {
            writeStart(buf, dive);
        }

        @Override
        public ResourceLocation id() {
            return ID;
        }
    }

    /** Server to client: the dive was cut short (bobber gone, rod put away, too far away). */
    record End(int diveId) implements CustomPacketPayload {
        static final ResourceLocation ID = Ids.of(Platform.MODID + ":end");

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(diveId);
        }

        @Override
        public ResourceLocation id() {
            return ID;
        }
    }

    /** Client to server: how the dive ended (see the kinds in {@code Dive}). */
    record Result(int diveId, int kind, int index) implements CustomPacketPayload {
        static final ResourceLocation ID = Ids.of(Platform.MODID + ":result");

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(diveId);
            buf.writeByte(kind);
            buf.writeVarInt(index + 1);
        }

        @Override
        public ResourceLocation id() {
            return ID;
        }
    }

    public static void register(RegisterPayloadHandlerEvent event) {
        IPayloadRegistrar registrar = event.registrar(Platform.MODID).versioned("7"); // 7: as Forge 1.20.1's network version 7 (1.16.0): tackle effects, lava paths, ledges and drifting rocks, void dives
        registrar.play(Start.ID, buf -> new Start(readStart(buf)), handler -> handler.client((p, ctx) -> ctx.workHandler().execute(() -> {
            if (FMLEnvironment.dist.isClient()) IGoByJake.salvagefishing.client.ClientDive.start(p.dive());
        })));
        registrar.play(End.ID, buf -> new End(buf.readVarInt()), handler -> handler.client((p, ctx) -> ctx.workHandler().execute(() -> {
            if (FMLEnvironment.dist.isClient()) IGoByJake.salvagefishing.client.ClientDive.end(p.diveId());
        })));
        registrar.play(Result.ID, buf -> new Result(buf.readVarInt(), buf.readByte(), buf.readVarInt() - 1), handler -> handler.server((p, ctx) -> ctx.workHandler().execute(() -> {
            if (ctx.player().orElse(null) instanceof ServerPlayer player) DiveServer.onResult(player, p.diveId(), p.kind(), p.index());
        })));
    }

    public static void sendStart(ServerPlayer player, DiveStart start) {
        PacketDistributor.PLAYER.with(player).send(new Start(start));
    }

    public static void sendEnd(ServerPlayer player, int id) {
        PacketDistributor.PLAYER.with(player).send(new End(id));
    }

    /** Client only. */
    public static void sendResult(int id, int kind, int index) {
        PacketDistributor.SERVER.noArg().send(new Result(id, kind, index));
    }

    static void writeStart(FriendlyByteBuf buf, DiveStart p) {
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

    static DiveStart readStart(FriendlyByteBuf buf) {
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
