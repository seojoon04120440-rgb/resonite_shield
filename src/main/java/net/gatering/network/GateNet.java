package net.gatering.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.gatering.GateConfig;
import net.gatering.GateRingMod;
import net.gatering.logic.GateLogic;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/** C2S: 키 동작, 웨이포인트 창 조작. S2C: 3인칭 모션. */
public final class GateNet {
    private GateNet() {}

    public static final Identifier C2S_ACTION = GateRingMod.id("gate_action");
    public static final Identifier C2S_WAYPOINT = GateRingMod.id("gate_waypoint");
    public static final Identifier S2C_ANIMATION = GateRingMod.id("gate_animation");

    public static final int ANIM_DRAW = 0, ANIM_CUT = 1, ANIM_SHUTTER = 2, ANIM_STEP = 3, ANIM_GATE = 4, ANIM_CLOSE = 5;

    public static void registerServer() {
        ServerPlayNetworking.registerGlobalReceiver(C2S_ACTION, (server, player, handler, buf, sender) -> {
            int action = buf.readVarInt();
            server.execute(() -> GateLogic.handle(player, action));
        });
        ServerPlayNetworking.registerGlobalReceiver(C2S_WAYPOINT, (server, player, handler, buf, sender) -> {
            int op = buf.readVarInt();
            int slot = buf.readVarInt();
            String name = buf.readString(64);
            double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
            if (slot < 0 || slot >= GateConfig.WAYPOINT_SLOTS) return;
            server.execute(() -> GateLogic.waypoint(player, op, slot, name, x, y, z));
        });
    }

    public static void broadcastAnimation(ServerPlayerEntity player, int animation) {
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(player)) ServerPlayNetworking.send(viewer, S2C_ANIMATION, buf(player.getId(), animation));
        ServerPlayNetworking.send(player, S2C_ANIMATION, buf(player.getId(), animation));
    }

    private static PacketByteBuf buf(int id, int anim) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(id);
        b.writeVarInt(anim);
        return b;
    }
}
