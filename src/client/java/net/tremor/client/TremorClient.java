package net.tremor.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.entity.Entity;
import net.tempestmaul.client.render.CameraShake;
import net.tremor.client.anim.TremorAnimations;
import net.tremor.client.render.EmbeddedGauntletRenderer;
import net.tremor.client.render.GauntletItemRenderer;
import net.tremor.client.render.GauntletWorn;
import net.tremor.client.render.TremorWaveRenderer;
import net.tremor.entity.TremorWaveEntity;
import net.tremor.network.TremorNet;
import net.tremor.registry.TremorBlocks;
import net.tremor.registry.TremorEntities;
import net.tremor.registry.TremorItems;

/**
 * 조작: 우클릭 짧게 = 단발 블래스트 / 꾹 = 1~3단계 차징 후 메가 쇼크 / 가까운 땅·벽을 향해 쏘면 반동 도약 /
 * 공중에서 아래로 쏘면 공중 강타 / 좌클릭 = 진동 펀치. 따로 쓰는 키는 없다.
 */
public class TremorClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(TremorEntities.WAVE, TremorWaveRenderer::new);
        BlockEntityRendererRegistry.register(TremorBlocks.EMBEDDED_BE, EmbeddedGauntletRenderer::new);
        GauntletItemRenderer gi = new GauntletItemRenderer();
        BuiltinItemRendererRegistry.INSTANCE.register(TremorItems.TREMOR_GAUNTLET, gi);
        BuiltinItemRendererRegistry.INSTANCE.register(TremorItems.OVERCLOCKED_GAUNTLET, gi);
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof PlayerEntityRenderer pr) helper.register(new GauntletWorn(pr));
        });
        TremorAnimations.init();
        TremorWaveEntity.CLIENT_FIRST_TICK = e -> {
            switch (e.getKind()) {
                case TremorWaveEntity.MEGA -> CameraShake.addAt(e.getPos(), 0.25f + e.getStage() * 0.12f, 10);
                case TremorWaveEntity.BURST -> CameraShake.addAt(e.getPos(), 0.6f, 18);
                default -> CameraShake.addAt(e.getPos(), 0.08f, 4);
            }
        };
        ClientPlayNetworking.registerGlobalReceiver(TremorNet.S2C_ANIMATION, (client, handler, buf, sender) -> {
            int id = buf.readVarInt(), anim = buf.readVarInt();
            client.execute(() -> {
                if (client.world == null) return;
                Entity e = client.world.getEntityById(id);
                if (!(e instanceof AbstractClientPlayerEntity p)) return;
                if (anim >= TremorNet.ANIM_STAGE1) {
                    if (p == client.player) CameraShake.add(0.08f + (anim - TremorNet.ANIM_STAGE1) * 0.06f);
                    return;
                }
                TremorAnimations.play(p, anim);
                if (anim == TremorNet.ANIM_SLAM_LAND) CameraShake.addAt(p.getPos(), 0.8f, 16);
                if (anim == TremorNet.ANIM_RECOIL && p == client.player) CameraShake.add(0.25f);
            });
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.world == null) return;
            for (AbstractClientPlayerEntity p : client.world.getPlayers()) TremorAnimations.updateLoop(p);
        });
    }
}
