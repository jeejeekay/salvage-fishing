package IGoByJake.salvagefishing.net;

import IGoByJake.salvagefishing.DiveServer;
import IGoByJake.salvagefishing.DiveStart;
import IGoByJake.salvagefishing.Gear;
import IGoByJake.salvagefishing.Platform;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The three messages of a dive (Forge 1.20.1):
 * server to client "a dive starts" and "the dive was cut short", client to server "how the dive ended".
 */
public final class Net {
    private static final String VERSION = "8"; // 2: lava dives (1.11.0); client and server must lay a dive out the same way. 3: tackle effects (1.12.2). 4: lava paths (1.12.3). 5: lava sway, void dives (1.13.0). 6: faster void, meteor sizes (1.14.0). 7: lava ledges and drifting rocks (1.16.0). 8: riders on asteroids in the void (2.1.0)
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(new ResourceLocation(Platform.MODID, "main"),
            () -> VERSION, VERSION::equals, VERSION::equals);

    private Net() {
    }

    /** Server to client: a dive starts. */
    record Start(DiveStart dive) {
    }

    /** Server to client: the dive was cut short (bobber gone, rod put away, too far away). */
    record End(int id) {
    }

    /** Client to server: how the dive ended (see the kinds in {@code Dive}). */
    record Result(int id, int kind, int index) {
    }

    public static void register() {
        int id = 0;
        CHANNEL.registerMessage(id++, Start.class, (p, buf) -> writeStart(buf, p.dive()), buf -> new Start(readStart(buf)),
                (p, ctx) -> onClient(ctx, () -> () -> IGoByJake.salvagefishing.client.ClientDive.start(p.dive())),
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, End.class, (p, buf) -> buf.writeVarInt(p.id()), buf -> new End(buf.readVarInt()),
                (p, ctx) -> onClient(ctx, () -> () -> IGoByJake.salvagefishing.client.ClientDive.end(p.id())),
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, Result.class, (p, buf) -> {
            buf.writeVarInt(p.id());
            buf.writeByte(p.kind());
            buf.writeVarInt(p.index() + 1);
        }, buf -> new Result(buf.readVarInt(), buf.readByte(), buf.readVarInt() - 1), (p, ctx) -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) ctx.get().enqueueWork(() -> DiveServer.onResult(player, p.id(), p.kind(), p.index()));
            ctx.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    private static void onClient(Supplier<NetworkEvent.Context> ctx, Supplier<Runnable> work) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, work));
        ctx.get().setPacketHandled(true);
    }

    public static void sendStart(ServerPlayer player, DiveStart start) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Start(start));
    }

    public static void sendEnd(ServerPlayer player, int id) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new End(id));
    }

    /** Client only. */
    public static void sendResult(int id, int kind, int index) {
        CHANNEL.sendToServer(new Result(id, kind, index));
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
