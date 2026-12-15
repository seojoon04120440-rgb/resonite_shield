package net.tempestmaul.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.tempestmaul.TempestMaulMod;
import net.tempestmaul.logic.MaulLogic;

/** C2S: 키 동작 (벼락·비행 시작/끝·슬램). S2C: 3인칭 모션·화면 흔들림. */
public final class MaulPackets {
    private MaulPackets() {}

    public static final Identifier C2S_ACTION = TempestMaulMod.id("maul_action");
    public static final Identifier S2C_ANIMATION = TempestMaulMod.id("maul_animation");

    public static final int ANIM_THROW = 0;
    public static final int ANIM_CATCH = 1;
    public static final int ANIM_SMASH = 2;
    public static final int ANIM_SUMMON = 3;
    public static final int ANIM_SLAM = 4;
    public static final int ANIM_SLAM_LAND = 5;
    public static final int ANIM_RECALL = 6;
    public static final int ANIM_UNWORTHY = 7;
    public static final int ANIM_FLY_START = 8;

    public static void registerServer() {
        ServerPlayNetworking.registerGlobalReceiver(C2S_ACTION, (server, player, handler, buf, sender) -> {
            int action = buf.readVarInt();
            server.execute(() -> MaulLogic.handle(player, action));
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
