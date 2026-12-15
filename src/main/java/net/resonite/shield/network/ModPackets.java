package net.resonite.shield.network;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.resonite.shield.ResoniteShieldMod;
import net.resonite.shield.item.ResoniteShieldItem;
import net.resonite.shield.logic.ShieldActions;
import net.resonite.shield.registry.ModItems;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * C2S: 투척/귀환, 배시 요청.
 * S2C: 3인칭 모션 재생, "방패를 등에 메고 있음" 상태(다른 플레이어 인벤토리는 클라가 모르므로 서버가 알려 준다).
 */
public final class ModPackets {
    private ModPackets() {}

    public static final Identifier C2S_ACTION = ResoniteShieldMod.id("shield_action");
    public static final Identifier S2C_ANIMATION = ResoniteShieldMod.id("shield_animation");
    public static final Identifier S2C_STOWED = ResoniteShieldMod.id("shield_stowed");

    public static final int ANIM_THROW = 0;
    public static final int ANIM_BASH = 1;
    public static final int ANIM_CATCH = 2;
    public static final int ANIM_PERFECT_CATCH = 3;
    public static final int ANIM_RECALL = 4;

    private static final Set<UUID> STOWED = new HashSet<>();

    public static void registerServer() {
        ServerPlayNetworking.registerGlobalReceiver(C2S_ACTION, (server, player, handler, buf, responseSender) -> {
            int action = buf.readVarInt();
            server.execute(() -> ShieldActions.handle(player, action));
        });

        // 등 뒤 방패 표시 동기화 (10틱마다 확인, 바뀐 경우에만 전송)
        ServerTickEvents.END_SERVER_TICK.register(ModPackets::tickStowed);
        EntityTrackingEvents.START_TRACKING.register((tracked, player) -> {
            if (tracked instanceof ServerPlayerEntity other && STOWED.contains(other.getUuid())) {
                ServerPlayNetworking.send(player, S2C_STOWED, stowedBuf(other.getId(), true));
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> STOWED.remove(handler.player.getUuid()));
    }

    // ───────────────────────── 모션 ─────────────────────────

    public static void broadcastAnimation(ServerPlayerEntity player, int animation, boolean leftArm) {
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(player)) {
            ServerPlayNetworking.send(viewer, S2C_ANIMATION, animationBuf(player.getId(), animation, leftArm));
        }
        ServerPlayNetworking.send(player, S2C_ANIMATION, animationBuf(player.getId(), animation, leftArm));
    }

    private static PacketByteBuf animationBuf(int entityId, int animation, boolean leftArm) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(entityId);
        buf.writeVarInt(animation);
        buf.writeBoolean(leftArm);
        return buf;
    }

    // ───────────────────────── 등 뒤 방패 ─────────────────────────

    private static void tickStowed(MinecraftServer server) {
        if (server.getTicks() % 10 != 0) return;
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            boolean stowed = hasStowedShield(player);
            boolean was = STOWED.contains(player.getUuid());
            if (stowed == was) continue;
            if (stowed) STOWED.add(player.getUuid()); else STOWED.remove(player.getUuid());
            for (ServerPlayerEntity viewer : PlayerLookup.tracking(player)) {
                ServerPlayNetworking.send(viewer, S2C_STOWED, stowedBuf(player.getId(), stowed));
            }
            ServerPlayNetworking.send(player, S2C_STOWED, stowedBuf(player.getId(), stowed));
        }
    }

    /** 손에는 없지만 인벤토리에 (던지지 않은) 방패가 있으면 등에 멘 것으로 본다. */
    private static boolean hasStowedShield(ServerPlayerEntity player) {
        if (player.getMainHandStack().isOf(ModItems.RESONITE_SHIELD) || player.getOffHandStack().isOf(ModItems.RESONITE_SHIELD)) {
            return false;
        }
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.main.size(); i++) {
            ItemStack s = inv.main.get(i);
            if (s.isOf(ModItems.RESONITE_SHIELD) && !ResoniteShieldItem.isThrown(s)) return true;
        }
        return false;
    }

    private static PacketByteBuf stowedBuf(int entityId, boolean stowed) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(entityId);
        buf.writeBoolean(stowed);
        return buf;
    }
}
