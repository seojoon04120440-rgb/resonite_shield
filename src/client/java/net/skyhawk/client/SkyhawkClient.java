package net.skyhawk.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.skyhawk.client.anim.SkyhawkAnimations;
import net.skyhawk.client.render.BlasterHud;
import net.skyhawk.client.render.BlasterItemRenderer;
import net.skyhawk.client.render.DroneItemRenderer;
import net.skyhawk.client.render.DroneRenderer;
import net.skyhawk.client.render.OffhandBlasterFeature;
import net.skyhawk.client.render.WingFeature;
import net.skyhawk.client.render.WingItemRenderer;
import net.skyhawk.client.sound.FlightSounds;
import net.skyhawk.network.SkyhawkNet;
import net.skyhawk.registry.SkyhawkEntities;
import net.skyhawk.registry.SkyhawkItems;
import net.tempestmaul.client.render.CameraShake;
import org.lwjgl.glfw.GLFW;

public class SkyhawkClient implements ClientModInitializer {
    /** C = 날개 펴기/접기, 왼쪽 Alt(누르고 있기, 또는 빈손 우클릭) = 날개 가드, M = 드론 띄우기/불러들이기 */
    public static KeyBinding deployKey, guardKey, droneKey;

    @Override
    public void onInitializeClient() {
        String cat = "category.hero_arsenal.skyhawk";
        deployKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.hero_arsenal.skyhawk_deploy", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_C, cat));
        guardKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.hero_arsenal.skyhawk_guard", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, cat));
        droneKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.hero_arsenal.skyhawk_drone", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_M, cat));

        BuiltinItemRendererRegistry.INSTANCE.register(SkyhawkItems.SKYHAWK_WINGS, new WingItemRenderer());
        BuiltinItemRendererRegistry.INSTANCE.register(SkyhawkItems.TWIN_BLASTERS, new BlasterItemRenderer());
        BuiltinItemRendererRegistry.INSTANCE.register(SkyhawkItems.WINGMAN_DRONE, new DroneItemRenderer());
        EntityRendererRegistry.register(SkyhawkEntities.WINGMAN_DRONE, DroneRenderer::new);
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof PlayerEntityRenderer pr) {
                helper.register(new WingFeature(pr));
                helper.register(new OffhandBlasterFeature(pr));
            }
        });
        WorldRenderEvents.AFTER_ENTITIES.register(net.skyhawk.client.render.FirstPersonWings::render);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(SkyhawkFx::render);
        WorldRenderEvents.END.register(SkyhawkDiag::frame);
        HudRenderCallback.EVENT.register(BlasterHud::render);
        SkyhawkAnimations.init();
        AccessoryRenderCompat.disableDefaultRender(SkyhawkItems.SKYHAWK_WINGS, net.kraken.registry.KrakenItems.KRAKEN_RIG,
                net.kraken.registry.KrakenItems.REINFORCED_KRAKEN_RIG);

        ClientPlayNetworking.registerGlobalReceiver(SkyhawkNet.S2C_STATE, (client, handler, buf, sender) -> {
            int id = buf.readVarInt(), mode = buf.readVarInt();
            boolean guard = buf.readBoolean();
            client.execute(() -> WingPoses.REMOTE.put(id, new int[]{mode, guard ? 1 : 0}));
        });
        ClientPlayNetworking.registerGlobalReceiver(SkyhawkNet.S2C_FX, (client, handler, buf, sender) -> {
            int id = buf.readVarInt(), type = buf.readVarInt();
            Vec3d pos = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            int extra = buf.readVarInt();
            client.execute(() -> {
                if (client.world == null) return;
                Entity e = client.world.getEntityById(id);
                AbstractClientPlayerEntity p = e instanceof AbstractClientPlayerEntity a ? a : null;
                double d = client.player == null ? 99 : client.player.getPos().distanceTo(pos);
                switch (type) {
                    case SkyhawkNet.FX_DEPLOY -> { if (p != null) SkyhawkAnimations.play(p, "deploy"); }
                    case SkyhawkNet.FX_FOLD -> { if (p != null) SkyhawkAnimations.play(p, "fold"); }
                    case SkyhawkNet.FX_HOP -> {
                        if (p != null) {
                            WingPoses.burst(id);
                            SkyhawkAnimations.play(p, "hop");
                        }
                    }
                    case SkyhawkNet.FX_SLAM -> {
                        SkyhawkFx.slam(pos, extra / 100.0);
                        if (p != null) SkyhawkAnimations.play(p, "slam");
                        if (d < 18 && p != client.player) CameraShake.add((float) (0.3 * (1 - d / 18)));
                    }
                    case SkyhawkNet.FX_GUARD -> SkyhawkFx.guardFlash(pos);
                    case SkyhawkNet.FX_OVERHEAT -> { if (p != null) SkyhawkFx.overheat(p); }
                    default -> { }
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(SkyhawkNet.S2C_TRACER, (client, handler, buf, sender) -> {
            int id = buf.readVarInt(), hand = buf.readByte();
            Vec3d end = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            int hit = buf.readByte();
            float heat = buf.readFloat();
            client.execute(() -> SkyhawkFx.onTracer(id, hand, end, hit, heat));
        });
        ClientPlayNetworking.registerGlobalReceiver(SkyhawkNet.S2C_PULSE, (client, handler, buf, sender) -> {
            int id = buf.readVarInt();
            Vec3d at = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            client.execute(() -> SkyhawkFx.onPulse(id, at));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> {
            WingPoses.REMOTE.clear();
            SkyhawkFx.clear();
        });

        ClientTickEvents.START_CLIENT_TICK.register(FlightController::startTick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            WingPoses.tick(client);
            FlightSounds.tick(client);
            if (client.world == null) return;
            for (AbstractClientPlayerEntity p : client.world.getPlayers()) SkyhawkAnimations.updateLoop(p);
        });
    }
}
