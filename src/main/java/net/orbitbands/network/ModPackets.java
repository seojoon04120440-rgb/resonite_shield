package net.orbitbands.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.orbitbands.OrbitBandsMod;
import net.orbitbands.logic.BandsLogic;

/** C2S: 동작 요청. S2C: 3인칭 모션 재생. */
public final class ModPackets {
    private ModPackets() {}

    public static final Identifier C2S_ACTION = OrbitBandsMod.id("bands_action");
    public static final Identifier S2C_ANIMATION = OrbitBandsMod.id("bands_animation");

    public static final int ANIM_FIRE_RIGHT = 0;
    public static final int ANIM_FIRE_LEFT = 1;
    public static final int ANIM_WHIP = 2;
    public static final int ANIM_AIR_STEP = 3;
    public static final int ANIM_VOLLEY = 4;
    public static final int ANIM_FORM = 5;
    public static final int ANIM_TINT = 6;
    // 푸른빛 (뇌광)
    public static final int ANIM_LASH = 7;
    public static final int ANIM_LASH_BACK = 8;
    public static final int ANIM_LEAP = 9;
    public static final int ANIM_SLAM = 10;
    public static final int ANIM_SLAM_LAND = 11;
    public static final int ANIM_PUNCH_RIGHT = 12;
    public static final int ANIM_PUNCH_LEFT = 13;

    public static void registerServer() {
        ServerPlayNetworking.registerGlobalReceiver(C2S_ACTION, (server, player, handler, buf, sender) -> {
            int action = buf.readVarInt();
            server.execute(() -> BandsLogic.handle(player, action));
        });
    }

    public static void broadcastAnimation(ServerPlayerEntity player, int animation) {
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(player)) {
            ServerPlayNetworking.send(viewer, S2C_ANIMATION, buf(player.getId(), animation));
        }
        ServerPlayNetworking.send(player, S2C_ANIMATION, buf(player.getId(), animation));
    }

    private static PacketByteBuf buf(int entityId, int animation) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(entityId);
        buf.writeVarInt(animation);
        return buf;
    }
}
