package net.grapple.network;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.grapple.GrappleMod;
import net.grapple.logic.GrappleLogic;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/** C2S: 입력(쏘기·놓기·좌클릭 줄·파쿠르 콤보). S2C: 3인칭 모션. */
public final class GrappleNet {
    private GrappleNet() {}

    public static final Identifier C2S_ACTION = GrappleMod.id("grapple_action");
    public static final Identifier S2C_ANIMATION = GrappleMod.id("grapple_animation");
    /** (entityId, kind, ticks): 결박·감전 상태 동기화 */
    public static final Identifier S2C_WEBBED = GrappleMod.id("grapple_webbed");
    /** (type, n, points...): 테이저 아크·그레네이드 폭발·파쇄 연출 */
    public static final Identifier S2C_COMBAT_FX = GrappleMod.id("grapple_combat_fx");

    public static final int OP_FIRE = 0, OP_RELEASE = 1, OP_STRAND = 2, OP_COMBO = 3, OP_MODE_CYCLE = 4, OP_COMBAT_FIRE = 5;

    public static final int ANIM_FIRE_R = 0, ANIM_FIRE_L = 1, ANIM_RELEASE = 2, ANIM_SLING_CHARGE = 3, ANIM_SLING_LAUNCH = 4,
            ANIM_ZIP = 5, ANIM_STRAND_R = 6, ANIM_STRAND_L = 7, ANIM_YANK = 8, ANIM_FINISHER = 9, ANIM_COMBO = 10,
            ANIM_KICK = 11, ANIM_BOUND_HIT = 12, ANIM_COMBO_PERFECT = 13, ANIM_LOB = 14, ANIM_MODE = 15;

    public static void registerServer() {
        ServerPlayNetworking.registerGlobalReceiver(C2S_ACTION, (server, player, handler, buf, sender) -> {
            int op = buf.readVarInt(), arg = buf.readVarInt();
            server.execute(() -> GrappleLogic.handle(player, op, arg));
        });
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
