package net.kraken.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.kraken.KrakenMod;
import net.kraken.logic.KrakenLogic;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

/** C2S: 입력. S2C: 촉수 동작(어느 촉수가 어디로/무엇을) — 모든 시청자가 같은 촉수 연출을 시뮬레이션한다. */
public final class KrakenNet {
    private KrakenNet() {}

    public static final Identifier C2S_ACTION = KrakenMod.id("kraken_action");
    public static final Identifier S2C_ACTION = KrakenMod.id("kraken_fx");

    public static final int OP_DEPLOY = 0, OP_STRIKE = 1, OP_GRAB = 2, OP_THROW = 3, OP_SWEEP = 4, OP_LEAP = 5;

    public static final int A_DEPLOY = 0, A_RETRACT = 1, A_STRIKE = 2, A_GRAB = 3, A_RELEASE = 4, A_THROW = 5, A_SWEEP = 6,
            A_LEAP = 7, A_SLAM = 8, A_IMPACT = 9;

    public static void registerServer() {
        ServerPlayNetworking.registerGlobalReceiver(C2S_ACTION, (server, player, handler, buf, sender) -> {
            int op = buf.readVarInt();
            server.execute(() -> KrakenLogic.handle(player, op));
        });
    }

    public static void broadcast(ServerPlayerEntity p, int action, int tentacle, int entityId, Vec3d point) {
        for (ServerPlayerEntity v : PlayerLookup.tracking(p)) ServerPlayNetworking.send(v, S2C_ACTION, buf(p.getId(), action, tentacle, entityId, point));
        ServerPlayNetworking.send(p, S2C_ACTION, buf(p.getId(), action, tentacle, entityId, point));
    }

    private static PacketByteBuf buf(int id, int action, int tentacle, int entityId, Vec3d point) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(id);
        b.writeVarInt(action);
        b.writeVarInt(tentacle);
        b.writeVarInt(entityId + 1);
        Vec3d q = point == null ? Vec3d.ZERO : point;
        b.writeDouble(q.x);
        b.writeDouble(q.y);
        b.writeDouble(q.z);
        return b;
    }
}
