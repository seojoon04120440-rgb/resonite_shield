package net.skyhawk.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.skyhawk.SkyhawkMod;
import net.skyhawk.logic.DroneLogic;
import net.skyhawk.logic.SkyhawkLogic;

/**
 * C2S: 날개 펴기/접기, 비행 상태(모드·가드), 제트 도약, 다이브 슬램(착지 속도), 드론 전환.
 * S2C: 다른 플레이어의 비행 상태, 연출(전개·접기·도약·슬램·가드·과열), 블래스터 탄도, 드론 펄스.
 */
public final class SkyhawkNet {
    private SkyhawkNet() {}

    public static final Identifier C2S = SkyhawkMod.id("skyhawk_action");
    public static final Identifier S2C_STATE = SkyhawkMod.id("skyhawk_state");
    public static final Identifier S2C_FX = SkyhawkMod.id("skyhawk_fx");
    public static final Identifier S2C_TRACER = SkyhawkMod.id("skyhawk_tracer");
    public static final Identifier S2C_PULSE = SkyhawkMod.id("skyhawk_pulse");

    public static final int OP_TOGGLE = 0, OP_STATE = 1, OP_HOP = 2, OP_SLAM = 3, OP_DRONE = 4;
    public static final int FX_DEPLOY = 0, FX_FOLD = 1, FX_HOP = 2, FX_SLAM = 3, FX_GUARD = 4, FX_OVERHEAT = 5;
    public static final int HIT_NONE = 0, HIT_BLOCK = 1, HIT_ENTITY = 2;

    public static void registerServer() {
        ServerPlayNetworking.registerGlobalReceiver(C2S, (server, player, handler, buf, sender) -> {
            int op = buf.readVarInt();
            int a = op == OP_STATE ? buf.readVarInt() : 0;
            boolean b = op == OP_STATE && buf.readBoolean();
            float f = op == OP_SLAM ? buf.readFloat() : 0f;
            server.execute(() -> {
                switch (op) {
                    case OP_TOGGLE -> SkyhawkLogic.toggle(player);
                    case OP_STATE -> SkyhawkLogic.setState(player, a, b);
                    case OP_HOP -> SkyhawkLogic.hop(player);
                    case OP_SLAM -> SkyhawkLogic.slam(player, f);
                    case OP_DRONE -> {
                        if (DroneLogic.active(player) != null || DroneLogic.hasDroneItem(player)) DroneLogic.toggle(player);
                    }
                    default -> { }
                }
            });
        });
    }

    private static void toAll(Entity around, PacketByteBuf b, Identifier ch) {
        for (ServerPlayerEntity v : PlayerLookup.tracking(around)) {
            if (v != around) ServerPlayNetworking.send(v, ch, new PacketByteBuf(b.copy()));
        }
        if (around instanceof ServerPlayerEntity sp) ServerPlayNetworking.send(sp, ch, new PacketByteBuf(b.copy()));
    }

    private static PacketByteBuf state(ServerPlayerEntity p, int mode, boolean guard) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(p.getId());
        b.writeVarInt(mode);
        b.writeBoolean(guard);
        return b;
    }

    public static void broadcastState(ServerPlayerEntity p, int mode, boolean guard) {
        PacketByteBuf b = state(p, mode, guard);
        for (ServerPlayerEntity v : PlayerLookup.tracking(p)) if (v != p) ServerPlayNetworking.send(v, S2C_STATE, new PacketByteBuf(b.copy()));
    }

    public static void sendState(ServerPlayerEntity to, ServerPlayerEntity about, int mode, boolean guard) {
        ServerPlayNetworking.send(to, S2C_STATE, state(about, mode, guard));
    }

    public static void fx(ServerPlayerEntity p, int type, Vec3d pos, int extra) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(p.getId());
        b.writeVarInt(type);
        b.writeDouble(pos.x);
        b.writeDouble(pos.y);
        b.writeDouble(pos.z);
        b.writeVarInt(extra);
        toAll(p, b, S2C_FX);
    }

    public static void tracer(ServerPlayerEntity p, int hand, Vec3d end, int hit, float heat) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(p.getId());
        b.writeByte(hand);
        b.writeDouble(end.x);
        b.writeDouble(end.y);
        b.writeDouble(end.z);
        b.writeByte(hit);
        b.writeFloat(heat);
        toAll(p, b, S2C_TRACER);
    }

    public static void pulse(Entity drone, Vec3d at) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(drone.getId());
        b.writeDouble(at.x);
        b.writeDouble(at.y);
        b.writeDouble(at.z);
        for (ServerPlayerEntity v : PlayerLookup.tracking(drone)) ServerPlayNetworking.send(v, S2C_PULSE, new PacketByteBuf(b.copy()));
    }
}
