package net.orbitbands.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.network.PacketByteBuf;
import net.orbitbands.BandsConfig;
import net.orbitbands.client.anim.BandsAnimations;
import net.orbitbands.client.render.BandsHud;
import net.orbitbands.client.render.BandsItemRenderer;
import net.orbitbands.client.render.FormationRenderer;
import net.orbitbands.client.render.RingProjectileRenderer;
import net.orbitbands.client.render.RingPulseRenderer;
import net.orbitbands.client.render.RingWhipRenderer;
import net.orbitbands.client.render.WornBands;
import net.orbitbands.entity.RingWhipEntity;
import net.orbitbands.item.OrbitBandsItem;
import net.orbitbands.logic.BandsLogic;
import net.orbitbands.network.ModPackets;
import net.orbitbands.registry.ModEntities;
import net.orbitbands.registry.ModItems;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.Set;

/**
 * 조작 (기본 키, 설정 → 조작 → 궤도 고리 에서 변경):
 *  J          : 금빛(유수) ↔ 푸른빛(뇌광). 빛깔마다 스킬이 바뀐다
 *  좌클릭      : 고리 사출 (꾹 누르면 좌우 번갈아 연사). 푸른빛은 코앞의 적에게 고리 주먹
 *  우클릭 꾹   : 금빛 = 앞쪽 회전 방어 / 푸른빛 = 사방 번개 돔
 *  방어 중 좌클릭 / N : 금빛 = 십환 일제 사격 / 푸른빛 = 뇌격 강하
 *  V          : 금빛 = 흐르는 채찍 (적 = 끌어오기, 블록 = 그래플) / 푸른빛 = 번개 사슬 휩쓸기
 *  공중에서 점프 : 공중 발판 (착지 전까지 3번)
 *  Z          : 손목 착용 ↔ 공중 부유
 * 이 모드팩의 레조나이트 방패(R, G, H)와 겹치지 않는 키를 골랐다 (같은 키를 두 모드가 쓰면 한쪽만 동작).
 */
public class OrbitBandsClient implements ClientModInitializer {
    public static KeyBinding whipKey, volleyKey, formKey, tintKey;
    private static int fireTimer;
    /** 이 틱에 그래플 중인 플레이어 id (모션용). */
    private static final Set<Integer> GRAPPLING = new HashSet<>();

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(ModEntities.RING, RingProjectileRenderer::new);
        EntityRendererRegistry.register(ModEntities.WHIP, RingWhipRenderer::new);
        EntityRendererRegistry.register(ModEntities.PULSE, RingPulseRenderer::new);
        EntityRendererRegistry.register(ModEntities.LASH, net.orbitbands.client.render.RingLashRenderer::new);
        BuiltinItemRendererRegistry.INSTANCE.register(ModItems.ORBIT_BANDS, new BandsItemRenderer());
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof PlayerEntityRenderer pr) helper.register(new WornBands(pr));
        });
        WorldRenderEvents.LAST.register(FormationRenderer::render);
        HudRenderCallback.EVENT.register(BandsHud::render);

        String cat = "category.orbit_bands";
        whipKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.orbit_bands.whip", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, cat));
        volleyKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.orbit_bands.volley", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_N, cat));
        formKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.orbit_bands.form", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_Z, cat));
        // 2.1.0: 빛깔 = 스킬 세트 전환. 예전 B 설정이 남지 않도록 키 이름을 바꿨다.
        tintKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.orbit_bands.stance", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, cat));

        BandsAnimations.init();
        ClientPlayNetworking.registerGlobalReceiver(ModPackets.S2C_ANIMATION, (client, handler, buf, sender) -> {
            int id = buf.readVarInt();
            int anim = buf.readVarInt();
            client.execute(() -> {
                if (client.world == null) return;
                Entity e = client.world.getEntityById(id);
                if (e instanceof AbstractClientPlayerEntity p) {
                    BandsAnimations.playAction(p, anim);
                    if (p == client.player) onLocalAction(p, anim);
                }
            });
        });

        ClientTickEvents.START_CLIENT_TICK.register(OrbitBandsClient::startTick);
        ClientTickEvents.END_CLIENT_TICK.register(OrbitBandsClient::endTick);
    }

    /** 좌클릭이 사출로 쓰이는 상태인가 (주 손에 고리, 또는 주 손이 비고 보조 손에 고리). */
    public static boolean leftClickFires(ClientPlayerEntity p) {
        if (MinecraftClient.getInstance().currentScreen != null) return false;
        if (OrbitBandsItem.isBands(p.getMainHandStack())) return true;
        return p.getMainHandStack().isEmpty() && OrbitBandsItem.isBands(p.getOffHandStack());
    }

    /**
     * 틱 시작 (바닐라 입력 처리보다 먼저): 좌클릭과 공중 점프를 가로챈다.
     * 공중 발판을 여기서 보는 이유: 땅에서 누른 점프는 이번 틱 이동 뒤에야 공중이 되므로, 이동 전에 확인해야 헷갈리지 않는다.
     */
    private static void startTick(MinecraftClient client) {
        ClientPlayerEntity p = client.player;
        if (p == null || client.currentScreen != null) return;
        boolean holding = !OrbitBandsItem.held(p).isEmpty();

        if (holding) {
            boolean airborne = !p.isOnGround() && !p.getAbilities().flying && !p.isTouchingWater() && !p.isClimbing()
                    && !p.hasVehicle() && !p.isFallFlying();
            while (client.options.jumpKey.wasPressed()) {
                if (airborne) send(BandsLogic.ACTION_AIR_STEP);
            }
        }

        if (leftClickFires(p)) {
            boolean pressed = false;
            while (client.options.attackKey.wasPressed()) pressed = true;
            if (OrbitBandsItem.isGuarding(p)) {
                if (pressed) send(BandsLogic.ACTION_VOLLEY);
                fireTimer = 0;
            } else if (pressed) {
                send(BandsLogic.ACTION_FIRE);
                fireTimer = BandsConfig.FIRE_INTERVAL;
            } else if (client.options.attackKey.isPressed()) {
                if (--fireTimer <= 0) {
                    send(BandsLogic.ACTION_FIRE);
                    fireTimer = BandsConfig.FIRE_INTERVAL;
                }
            } else {
                fireTimer = 0;
            }
        }
    }

    private static void endTick(MinecraftClient client) {
        ClientPlayerEntity p = client.player;
        if (p != null) {
            boolean holding = !OrbitBandsItem.held(p).isEmpty();
            while (net.resonite.shield.client.KeyEdge.consume(whipKey)) if (holding) send(BandsLogic.ACTION_WHIP);
            while (net.resonite.shield.client.KeyEdge.consume(volleyKey)) if (holding) send(BandsLogic.ACTION_VOLLEY);
            while (net.resonite.shield.client.KeyEdge.consume(formKey)) if (holding) send(BandsLogic.ACTION_FORM);
            while (net.resonite.shield.client.KeyEdge.consume(tintKey)) if (holding) send(BandsLogic.ACTION_TINT);
        }
        if (client.world == null) return;
        GRAPPLING.clear();
        for (Entity e : client.world.getEntities()) {
            if (e instanceof RingWhipEntity w && w.isGrappling() && w.getOwner() != null) GRAPPLING.add(w.getOwner().getId());
        }
        Set<Integer> alive = new HashSet<>();
        for (AbstractClientPlayerEntity pl : client.world.getPlayers()) {
            BandsAnimations.updateLoop(pl, GRAPPLING.contains(pl.getId()));
            net.orbitbands.client.render.Trails.tick(pl);
            alive.add(pl.getId());
        }
        net.orbitbands.client.render.Trails.prune(alive);
    }

    private static void onLocalAction(AbstractClientPlayerEntity p, int anim) {
        if (anim == ModPackets.ANIM_VOLLEY) BandsHud.onVolley();
        if (anim == ModPackets.ANIM_LEAP || anim == ModPackets.ANIM_SLAM) BandsHud.onSlam();
        // 1인칭 주먹: 사출한 팔을 휘두른다 (이 클라이언트에서만)
        if (anim == ModPackets.ANIM_FIRE_RIGHT || anim == ModPackets.ANIM_FIRE_LEFT || anim == ModPackets.ANIM_WHIP
                || anim == ModPackets.ANIM_PUNCH_RIGHT || anim == ModPackets.ANIM_PUNCH_LEFT
                || anim == ModPackets.ANIM_LASH || anim == ModPackets.ANIM_LASH_BACK) {
            boolean leftArm = anim == ModPackets.ANIM_FIRE_LEFT || anim == ModPackets.ANIM_PUNCH_LEFT;
            boolean mainIsLeft = p.getMainArm() == net.minecraft.util.Arm.LEFT;
            p.swingHand(leftArm == mainIsLeft ? net.minecraft.util.Hand.MAIN_HAND : net.minecraft.util.Hand.OFF_HAND, false);
        }
    }

    private static void send(int action) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(action);
        ClientPlayNetworking.send(ModPackets.C2S_ACTION, buf);
    }
}
