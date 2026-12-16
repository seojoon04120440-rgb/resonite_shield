package net.grapple.combat;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.grapple.network.GrappleNet;
import net.grapple.registry.GrappleEffects;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.tempestmaul.logic.Lightning;

import java.util.List;

/**
 * 결박·감전 적용과 클라이언트 동기화. 다른 엔티티의 상태 효과는 원래 클라이언트로 오지 않으므로
 * (고치·스파크를 그리려면 알아야 한다) 따로 패킷을 보낸다.
 */
public final class WebbedEffectHandler {
    private WebbedEffectHandler() {}

    public static final int KIND_NONE = 0, KIND_WEBBED = 1, KIND_SHOCKED = 2;
    public static final int WEB_TICKS = 80;
    public static final int SHOCK_TICKS = 26;

    /** 결박해도 되는 상대: 몬스터·동물 등 (내 편·보호 대상 제외), 플레이어는 PvP 가 켜졌을 때만 */
    public static boolean canWeb(LivingEntity e, PlayerEntity owner) {
        if (e instanceof PlayerEntity) return Lightning.canHurt(e, owner);
        return Lightning.canPush(e, owner);
    }

    public static boolean isWebbed(LivingEntity e) {
        return e.hasStatusEffect(GrappleEffects.WEBBED);
    }

    public static boolean isHeld(LivingEntity e) {
        return e.hasStatusEffect(GrappleEffects.WEBBED) || e.hasStatusEffect(GrappleEffects.SHOCKED);
    }

    public static void web(LivingEntity e, PlayerEntity owner, int ticks) {
        e.addStatusEffect(new StatusEffectInstance(GrappleEffects.WEBBED, ticks, 0, false, false, true), owner);
        sync(e, KIND_WEBBED, ticks);
    }

    public static void shock(LivingEntity e, PlayerEntity owner, int ticks) {
        e.addStatusEffect(new StatusEffectInstance(GrappleEffects.SHOCKED, ticks, 0, false, false, true), owner);
        if (!isWebbed(e)) sync(e, KIND_SHOCKED, ticks);
    }

    /** 결박을 끊는다 (당기기로 파쇄) */
    public static void breakFree(LivingEntity e) {
        e.removeStatusEffect(GrappleEffects.WEBBED);
        e.removeStatusEffect(GrappleEffects.SHOCKED);
        sync(e, KIND_NONE, 0);
    }

    public static void sync(LivingEntity e, int kind, int ticks) {
        if (e.getWorld().isClient) return;
        for (ServerPlayerEntity v : PlayerLookup.tracking(e)) ServerPlayNetworking.send(v, GrappleNet.S2C_WEBBED, buf(e.getId(), kind, ticks));
        if (e instanceof ServerPlayerEntity sp) ServerPlayNetworking.send(sp, GrappleNet.S2C_WEBBED, buf(e.getId(), kind, ticks));
    }

    private static PacketByteBuf buf(int id, int kind, int ticks) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(id);
        b.writeVarInt(kind);
        b.writeVarInt(ticks);
        return b;
    }

    // ── 연출 패킷 (테이저 아크·그레네이드 폭발·파쇄 스파크) ──
    public static final int FX_ARC = 0, FX_BURST = 1, FX_SHATTER = 2, FX_SPLAT = 3;

    public static void fx(LivingEntity anchor, int type, List<Vec3d> points) {
        fxAt(anchor.getWorld(), anchor.getPos(), type, points);
    }

    public static void fxAt(net.minecraft.world.World w, Vec3d where, int type, List<Vec3d> points) {
        if (!(w instanceof net.minecraft.server.world.ServerWorld sw)) return;
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(type);
        b.writeVarInt(points.size());
        for (Vec3d p : points) {
            b.writeDouble(p.x);
            b.writeDouble(p.y);
            b.writeDouble(p.z);
        }
        for (ServerPlayerEntity v : PlayerLookup.around(sw, where, 96)) ServerPlayNetworking.send(v, GrappleNet.S2C_COMBAT_FX, new PacketByteBuf(b.copy()));
    }
}
