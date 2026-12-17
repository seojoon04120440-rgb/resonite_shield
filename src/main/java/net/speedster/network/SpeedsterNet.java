package net.speedster.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.speedster.SpeedsterMod;
import net.speedster.logic.SpeedsterLogic;

/**
 * C2S: 블리츠 토글, 빈손 우클릭(투사체 회수·들어 옮기기), 허공 좌클릭(투사체 되돌리기).
 * S2C: 상태(능력·블리츠), 딜레이 타격 표식, 들고 있는 대상, 각성 연출, 해제 폭발, 모션.
 */
public final class SpeedsterNet {
    private SpeedsterNet() {}

    public static final Identifier C2S = SpeedsterMod.id("speedster_action");
    public static final Identifier S2C_STATE = SpeedsterMod.id("speedster_state");
    public static final Identifier S2C_MARK = SpeedsterMod.id("speedster_mark");
    public static final Identifier S2C_CARRY = SpeedsterMod.id("speedster_carry");
    public static final Identifier S2C_FX = SpeedsterMod.id("speedster_fx");

    public static final int OP_TOGGLE = 0, OP_USE = 1, OP_DEFLECT = 2;
    public static final int FX_AWAKEN = 0, FX_ON = 1, FX_OFF = 2, FX_BURST = 3, FX_DEFLECT = 4, FX_CATCH = 5, FX_CARRY = 6, FX_DROP = 7;

    public static void registerServer() {
        ServerPlayNetworking.registerGlobalReceiver(C2S, (server, player, handler, buf, sender) -> {
            int op = buf.readVarInt();
            server.execute(() -> SpeedsterLogic.handle(player, op));
        });
    }

    private static void toAll(Entity around, ServerPlayerEntity self, Identifier ch, PacketByteBuf b) {
        for (ServerPlayerEntity v : PlayerLookup.tracking(around)) if (v != self) ServerPlayNetworking.send(v, ch, new PacketByteBuf(b.copy()));
        if (self != null) ServerPlayNetworking.send(self, ch, new PacketByteBuf(b.copy()));
        else if (around instanceof ServerPlayerEntity sp) ServerPlayNetworking.send(sp, ch, new PacketByteBuf(b.copy()));
    }

    public static PacketByteBuf state(ServerPlayerEntity p, boolean power, boolean active) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(p.getId());
        b.writeBoolean(power);
        b.writeBoolean(active);
        return b;
    }

    public static void broadcastState(ServerPlayerEntity p, boolean power, boolean active) {
        toAll(p, p, S2C_STATE, state(p, power, active));
    }

    public static void sendState(ServerPlayerEntity to, ServerPlayerEntity about, boolean power, boolean active) {
        ServerPlayNetworking.send(to, S2C_STATE, state(about, power, active));
    }

    public static void mark(Entity target, int hits) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(target.getId());
        b.writeVarInt(hits);
        toAll(target, null, S2C_MARK, b);
    }

    public static void carry(ServerPlayerEntity p, Entity target, boolean carried) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(target.getId());
        b.writeBoolean(carried);
        b.writeVarInt(p.getId());
        toAll(p, p, S2C_CARRY, b);
    }

    public static void fx(ServerPlayerEntity p, int type, double x, double y, double z) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(p.getId());
        b.writeVarInt(type);
        b.writeDouble(x);
        b.writeDouble(y);
        b.writeDouble(z);
        toAll(p, p, S2C_FX, b);
    }
}
