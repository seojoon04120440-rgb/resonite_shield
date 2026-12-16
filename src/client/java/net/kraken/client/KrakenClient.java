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
    /** 리그 전용 키 (방패 키를 빌려 쓰지 않는다). 키 상태는 KeyEdge 로 직접 읽어 다른 모드와 키가 겹쳐도 동작. */
    public static net.minecraft.client.option.KeyBinding deployKey, sweepKey;

    @Override
    public void onInitializeClient() {
        String cat = "category.hero_arsenal.kraken";
        deployKey = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(new net.minecraft.client.option.KeyBinding(
                "key.hero_arsenal.kraken_deploy", net.minecraft.client.util.InputUtil.Type.KEYSYM, org.lwjgl.glfw.GLFW.GLFW_KEY_R, cat));
        sweepKey = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(new net.minecraft.client.option.KeyBinding(
                "key.hero_arsenal.kraken_sweep", net.minecraft.client.util.InputUtil.Type.KEYSYM, org.lwjgl.glfw.GLFW.GLFW_KEY_G, cat));
        KrakenItemRenderer ir = new KrakenItemRenderer();
        BuiltinItemRendererRegistry.INSTANCE.register(KrakenItems.KRAKEN_RIG, ir);
        BuiltinItemRendererRegistry.INSTANCE.register(KrakenItems.REINFORCED_KRAKEN_RIG, ir);
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof PlayerEntityRenderer pr) helper.register(new HarnessFeature(pr));
        });
        WorldRenderEvents.LAST.register(RigRenderer::render);
        KrakenAnimations.init();
        // 진단 명령어: /heroarsenal debug — 클라이언트가 리그를 어떻게 보는지 채팅과 로그에 출력
        net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback.EVENT.register((dispatcher, reg) ->
                dispatcher.register(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("heroarsenal")
                        .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("debug").executes(ctx -> {
                            var pl = ctx.getSource().getPlayer();
                            org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger("hero_arsenal/kraken");
                            log.info("[크라켄 진단] 시작");
                            for (String line : net.kraken.compat.AccessoryDebug.report(pl)) {
                                log.info("[크라켄 진단] {}", line);
                                ctx.getSource().sendFeedback(net.minecraft.text.Text.literal(line));
                            }
                            var key = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(deployKey);
                            String k = "전개 키=" + key.getTranslationKey() + " sim=" + (net.kraken.client.sim.RigSims.get(pl.getId()) != null);
                            log.info("[크라켄 진단] {}", k);
                            ctx.getSource().sendFeedback(net.minecraft.text.Text.literal(k));
                            return 1;
                        }))));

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
