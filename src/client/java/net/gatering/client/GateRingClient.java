package net.gatering.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.gatering.client.anim.GateAnimations;
import net.gatering.client.render.AimPreview;
import net.gatering.client.render.GateRingItemRenderer;
import net.gatering.client.render.PortalRenderer;
import net.gatering.client.screen.GateScreen;
import net.gatering.item.GateRingItem;
import net.gatering.logic.GateLogic;
import net.gatering.network.GateNet;
import net.gatering.registry.GateEntities;
import net.gatering.registry.GateItems;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.network.PacketByteBuf;
import org.lwjgl.glfw.GLFW;

/**
 * 조작 (기본 키, 설정 → 조작 → 관문 반지):
 *  우클릭              : 시선 끝에 포털 (1번 → 2번이 짝, 3번째부터 릴레이 P1→P2→…→P1, 최대 6개)
 *  웅크리고 우클릭      : 내 포털 전부 닫기 (경계면에 걸린 적 절단)
 *  좌클릭              : 포털 깎기 (눈앞을 베는 작은 포털)
 *  웅크리고 좌클릭      : 스텝 워프 (10블록 순간 이동, 속도 유지)
 *  K                  : 카운터 셔터 (눈앞 방어 포털 → 바라보는 적의 등 뒤)
 *  U                  : 웨이포인트 창 (10칸 저장·이름·삭제, 클릭으로 관문 열기, 좌표 입력)
 * 다른 무기 키(R·G·H / Z·J·V·N / Y·B)와 겹치지 않는다.
 */
public class GateRingClient implements ClientModInitializer {
    public static KeyBinding shutterKey, menuKey;

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(GateEntities.PORTAL, PortalRenderer::new);
        BuiltinItemRendererRegistry.INSTANCE.register(GateItems.GATE_RING, new GateRingItemRenderer());
        WorldRenderEvents.LAST.register(AimPreview::render);
        net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof net.minecraft.client.render.entity.PlayerEntityRenderer pr) helper.register(new net.gatering.client.render.GateRingWorn(pr));
        });
        String cat = "category.gate_ring";
        shutterKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.gate_ring.shutter", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, cat));
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.gate_ring.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_U, cat));
        GateAnimations.init();

        ClientPlayNetworking.registerGlobalReceiver(GateNet.S2C_ANIMATION, (client, handler, buf, sender) -> {
            int id = buf.readVarInt(), anim = buf.readVarInt();
            client.execute(() -> {
                if (client.world == null) return;
                Entity e = client.world.getEntityById(id);
                if (e instanceof AbstractClientPlayerEntity p) GateAnimations.play(p, anim);
            });
        });

        // 좌클릭은 바닐라 공격보다 먼저 가로챈다 (틱 시작)
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            if (client.player == null || client.currentScreen != null) return;
            if (!GateRingItem.isRing(client.player.getMainHandStack())) return;
            boolean pressed = false;
            while (client.options.attackKey.wasPressed()) pressed = true;
            if (pressed) send(client.player.isSneaking() ? GateLogic.ACTION_STEP : GateLogic.ACTION_CUT);
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) return;
            boolean holding = !GateRingItem.held(client.player).isEmpty();
            while (net.resonite.shield.client.KeyEdge.consume(shutterKey)) if (holding) send(GateLogic.ACTION_SHUTTER);
            while (net.resonite.shield.client.KeyEdge.consume(menuKey)) if (holding && client.currentScreen == null) client.setScreen(new GateScreen());
        });
    }

    private static void send(int action) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(action);
        ClientPlayNetworking.send(GateNet.C2S_ACTION, buf);
    }
}
