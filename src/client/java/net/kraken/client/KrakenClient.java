package net.kraken.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.kraken.client.anim.KrakenAnimations;
import net.kraken.client.render.HarnessFeature;
import net.kraken.client.render.KrakenItemRenderer;
import net.kraken.client.render.RigRenderer;
import net.kraken.client.sim.RigSim;
import net.kraken.client.sim.RigSims;
import net.kraken.network.KrakenNet;
import net.kraken.registry.KrakenItems;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.tempestmaul.client.render.CameraShake;

public class KrakenClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        KrakenItemRenderer ir = new KrakenItemRenderer();
        BuiltinItemRendererRegistry.INSTANCE.register(KrakenItems.KRAKEN_RIG, ir);
        BuiltinItemRendererRegistry.INSTANCE.register(KrakenItems.REINFORCED_KRAKEN_RIG, ir);
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof PlayerEntityRenderer pr) helper.register(new HarnessFeature(pr));
        });
        WorldRenderEvents.LAST.register(RigRenderer::render);
        KrakenAnimations.init();

        ClientPlayNetworking.registerGlobalReceiver(KrakenNet.S2C_ACTION, (client, handler, buf, sender) -> {
            int id = buf.readVarInt(), action = buf.readVarInt(), tentacle = buf.readVarInt(), ent = buf.readVarInt() - 1;
            Vec3d point = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            client.execute(() -> {
                if (client.world == null) return;
                Entity e = client.world.getEntityById(id);
                if (!(e instanceof AbstractClientPlayerEntity p)) return;
                RigSim s = RigSims.get(id);
                if (s != null) s.onAction(action, tentacle, ent, point, client.world.getTime());
                KrakenAnimations.play(p, action, tentacle);
                if (client.player != null) {
                    double d = client.player.getPos().distanceTo(point);
                    switch (action) {
                        case KrakenNet.A_SLAM -> { if (d < 14) CameraShake.add(0.22f * (float) (1 - d / 14)); }
                        case KrakenNet.A_IMPACT -> { if (d < 16) CameraShake.add(0.3f * (float) (1 - d / 16)); }
                        case KrakenNet.A_SWEEP -> { if (p == client.player) CameraShake.add(0.12f); }
                        default -> { }
                    }
                }
            });
        });
        ClientTickEvents.START_CLIENT_TICK.register(KrakenController::startTick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            RigSims.tick(client);
            if (client.world == null) return;
            for (AbstractClientPlayerEntity p : client.world.getPlayers()) KrakenAnimations.updateLoop(p);
        });
    }
}
