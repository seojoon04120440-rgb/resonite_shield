package net.tremor.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.tremor.TremorMod;

/** S2C: 3인칭 모션 + 차징 단계 (화면 흔들림). */
public final class TremorNet {
    private TremorNet() {}

    public static final Identifier S2C_ANIMATION = TremorMod.id("tremor_animation");
    public static final int ANIM_BLAST = 0, ANIM_MEGA = 1, ANIM_RECOIL = 2, ANIM_SLAM = 3, ANIM_SLAM_LAND = 4, ANIM_PUNCH = 5,
            ANIM_STAGE1 = 6, ANIM_STAGE2 = 7, ANIM_STAGE3 = 8;

    public static void registerServer() {
    }

    public static void broadcastAnimation(ServerPlayerEntity player, int animation) {
        for (ServerPlayerEntity v : PlayerLookup.tracking(player)) ServerPlayNetworking.send(v, S2C_ANIMATION, buf(player.getId(), animation));
        ServerPlayNetworking.send(player, S2C_ANIMATION, buf(player.getId(), animation));
    }

    private static PacketByteBuf buf(int id, int anim) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(id);
        b.writeVarInt(anim);
        return b;
    }
}
