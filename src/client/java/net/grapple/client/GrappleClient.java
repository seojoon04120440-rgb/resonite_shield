package net.grapple.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.grapple.client.anim.GrappleAnimations;
import net.grapple.client.render.AnchorPreview;
import net.grapple.client.render.CuffsItemRenderer;
import net.grapple.client.render.CuffsWorn;
import net.grapple.client.render.GrappleHud;
import net.grapple.client.render.GrappleLineRenderer;
import net.grapple.item.GrappleCuffsItem;
import net.grapple.network.GrappleNet;
import net.grapple.registry.GrappleEntities;
import net.grapple.registry.GrappleItems;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.entity.Entity;
import net.tempestmaul.client.render.CameraShake;

/**
 * 조작 (커프를 주 손에): 우클릭 꾹 = 스윙(높은 곳) / 지면 슬링샷(앞쪽 바닥), 떼면 놓기·발사.
 * 스윙 중 점프 꾹 = 감기, 웅크리기 꾹 = 풀기, 이동키 = 흔들기.
 * 좌클릭 = 생물 결박 → 한 번 더 = 당기기 → 바로 펀치 = 피니셔 / 블록이면 지퍼 당김. 근접 대상이 있으면 그냥 펀치.
 * 착지 순간 점프 = 파쿠르 콤보 부스트. 새 키는 없다.
 */
public class GrappleClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(GrappleEntities.LINE, GrappleLineRenderer::new);
        EntityRendererRegistry.register(GrappleEntities.COMBAT_WEB, net.grapple.client.render.CombatWebProjectileRenderer::new);
        WorldRenderEvents.LAST.register(net.grapple.client.combat.CombatFxClient::render);
        ClientPlayNetworking.registerGlobalReceiver(GrappleNet.S2C_WEBBED, (client, handler, buf, sender) -> {
            int id = buf.readVarInt(), kind = buf.readVarInt(), ticks = buf.readVarInt();
            client.execute(() -> net.grapple.client.combat.CombatFxClient.onWebbed(id, kind, ticks));
        });
        ClientPlayNetworking.registerGlobalReceiver(GrappleNet.S2C_COMBAT_FX, (client, handler, buf, sender) -> {
            int type = buf.readVarInt(), n = Math.min(64, buf.readVarInt());
            java.util.List<net.minecraft.util.math.Vec3d> pts = new java.util.ArrayList<>(n);
            for (int i = 0; i < n; i++) pts.add(new net.minecraft.util.math.Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble()));
            client.execute(() -> {
                net.grapple.client.combat.CombatFxClient.onFx(type, pts);
                if (client.player != null && !pts.isEmpty()) {
                    double d = client.player.getPos().distanceTo(pts.get(0));
                    if (type == net.grapple.combat.WebbedEffectHandler.FX_BURST && d < 16) CameraShake.add(0.2f * (float) (1 - d / 16));
                    if (type == net.grapple.combat.WebbedEffectHandler.FX_ARC && d < 12) CameraShake.add(0.08f);
                }
            });
        });
        BuiltinItemRendererRegistry.INSTANCE.register(GrappleItems.GRAPPLE_CUFFS, new CuffsItemRenderer());
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof PlayerEntityRenderer pr) helper.register(new CuffsWorn(pr));
        });
        GrappleCuffsItem.CLIENT_PLAYER = () -> MinecraftClient.getInstance().player;
        HudRenderCallback.EVENT.register(GrappleHud::render);
        WorldRenderEvents.LAST.register(AnchorPreview::render);
        GrappleAnimations.init();

        ClientPlayNetworking.registerGlobalReceiver(GrappleNet.S2C_ANIMATION, (client, handler, buf, sender) -> {
            int id = buf.readVarInt(), anim = buf.readVarInt();
            client.execute(() -> {
                if (client.world == null) return;
                Entity e = client.world.getEntityById(id);
                if (!(e instanceof AbstractClientPlayerEntity p)) return;
                GrappleAnimations.play(p, anim);
                if (p == client.player) {
                    switch (anim) {
                        case GrappleNet.ANIM_FINISHER -> CameraShake.add(0.35f);
                        case GrappleNet.ANIM_KICK -> CameraShake.add(0.18f);
                        case GrappleNet.ANIM_YANK -> CameraShake.add(0.08f);
                        default -> { }
                    }
                }
            });
        });
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            GrappleClientState.refresh(client.world);
            SwingController.startTick(client);
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            SwingController.endTick(client);
            net.grapple.client.combat.CombatFxClient.tick(client);
            if (client.world == null) return;
            for (AbstractClientPlayerEntity p : client.world.getPlayers()) GrappleAnimations.updateLoop(p);
        });
    }
}
