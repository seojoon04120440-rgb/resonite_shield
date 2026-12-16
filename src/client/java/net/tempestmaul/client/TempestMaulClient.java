package net.tempestmaul.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.tempestmaul.client.anim.MaulAnimations;
import net.tempestmaul.client.render.CameraShake;
import net.tempestmaul.client.render.MaulEntityRenderer;
import net.tempestmaul.client.render.MaulFx;
import net.tempestmaul.client.render.MaulHud;
import net.tempestmaul.client.render.MaulItemRenderer;
import net.tempestmaul.client.render.StormArcRenderer;
import net.tempestmaul.entity.StormArcEntity;
import net.tempestmaul.item.TempestMaulItem;
import net.tempestmaul.logic.MaulLogic;
import net.tempestmaul.logic.Worthy;
import net.tempestmaul.network.MaulPackets;
import net.tempestmaul.registry.MaulEntities;
import net.tempestmaul.registry.MaulItems;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.Set;

/**
 * 조작 (기본 키, 설정 → 조작 → 폭풍추에서 변경):
 *  좌클릭           : 근접. 공격 게이지가 꽉 차 있으면 강타 (벼락 + 충격파 + 연쇄 번개)
 *  우클릭 꾹 → 놓기 : 투척 (오래 당길수록 빠름). 날아가 있거나 박혀 있을 때 우클릭 = 즉시 귀환
 *  Y               : 벼락 소환 (십자선이 가리키는 곳 + 연쇄 번개)
 *  공중에서 점프    : 망치 끌기 비행 시작, 점프를 누르고 있는 동안 시선 방향으로 비행 (한 번 뜬 동안 총 5초, 착지하면 다시 참)
 *  B / 비행 중 웅크리기 : 공중 슬램
 * 방패(R·G·H), 고리(Z·J·V·N) 와 겹치지 않는 키를 골랐다.
 */
public class TempestMaulClient implements ClientModInitializer {
    public static KeyBinding thunderKey, slamKey;
    private static boolean flySent;
    private static boolean prevSneak;

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(MaulEntities.MAUL, MaulEntityRenderer::new);
        EntityRendererRegistry.register(MaulEntities.ARC, StormArcRenderer::new);
        BuiltinItemRendererRegistry.INSTANCE.register(MaulItems.TEMPEST_MAUL, new MaulItemRenderer());
        WorldRenderEvents.LAST.register(MaulFx::render);
        HudRenderCallback.EVENT.register(MaulHud::render);

        String cat = "category.tempest_maul";
        thunderKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.tempest_maul.thunder", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_Y, cat));
        slamKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.tempest_maul.slam", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B, cat));

        Worthy.CLIENT_PLAYER = () -> MinecraftClient.getInstance().player;
        StormArcEntity.CLIENT_FIRST_TICK = e -> {
            MinecraftClient c = MinecraftClient.getInstance();
            if (e.getKind() == StormArcEntity.BOLT) {
                if (c.world != null) c.world.setLightningTicksLeft(2);   // 하늘이 번쩍
                CameraShake.addAt(e.getPos(), 0.55f * e.getScale(), 24);
            }
        };

        MaulAnimations.init();
        ClientPlayNetworking.registerGlobalReceiver(MaulPackets.S2C_ANIMATION, (client, handler, buf, sender) -> {
            int id = buf.readVarInt();
            int anim = buf.readVarInt();
            client.execute(() -> {
                if (client.world == null) return;
                Entity e = client.world.getEntityById(id);
                if (!(e instanceof AbstractClientPlayerEntity p)) return;
                MaulAnimations.playAction(p, anim);
                switch (anim) {
                    case MaulPackets.ANIM_SLAM_LAND -> CameraShake.addAt(p.getPos(), 0.9f, 20);
                    case MaulPackets.ANIM_SMASH -> CameraShake.addAt(p.getPos(), 0.35f, 8);
                    case MaulPackets.ANIM_CATCH -> { if (p == client.player) CameraShake.add(0.18f); }
                    case MaulPackets.ANIM_UNWORTHY -> { if (p == client.player) CameraShake.add(0.5f); }
                    case MaulPackets.ANIM_SUMMON -> { if (p == client.player) MaulHud.onThunder(); }
                    default -> { }
                }
            });
        });

        ClientTickEvents.START_CLIENT_TICK.register(TempestMaulClient::startTick);
        ClientTickEvents.END_CLIENT_TICK.register(TempestMaulClient::endTick);
    }

    /** 주 손에 든, 던지지 않은 폭풍추. */
    private static ItemStack wielded(ClientPlayerEntity p) {
        ItemStack s = p.getMainHandStack();
        return TempestMaulItem.isMaul(s) && !TempestMaulItem.isThrown(s) ? s : ItemStack.EMPTY;
    }

    /**
     * 틱 시작 (바닐라 입력보다 먼저): 공중에서 새로 누른 점프 = 비행 시작, 점프를 떼면 비행 끝,
     * 비행 중 웅크리기를 새로 누르면 슬램.
     */
    private static void startTick(MinecraftClient client) {
        ClientPlayerEntity p = client.player;
        if (p == null || client.currentScreen != null) {
            prevSneak = false;
            return;
        }
        ItemStack s = wielded(p);
        boolean flying = !s.isEmpty() && TempestMaulItem.isFlying(s);
        if (!s.isEmpty()) {
            boolean airborne = !p.isOnGround() && !p.getAbilities().flying && !p.isTouchingWater() && !p.isClimbing()
                    && !p.hasVehicle() && !p.isFallFlying();
            // 눌린 점프는 매 틱 전부 소모한다. 땅에서 누른 점프가 남아 있다가 다음 틱(공중)에서
            // "공중 점프"로 읽혀 점프할 때마다 비행이 켜지던 버그 (2.2.4 수정)
            boolean jumpPressed = false;
            while (client.options.jumpKey.wasPressed()) jumpPressed = true;
            if (!flying && airborne && jumpPressed) {
                send(MaulLogic.ACTION_FLY_START);
                flySent = true;
            }
            if ((flying || flySent) && !client.options.jumpKey.isPressed()) {
                send(MaulLogic.ACTION_FLY_STOP);
                flySent = false;
            }
            boolean sneak = client.options.sneakKey.isPressed();
            if (flying && sneak && !prevSneak) send(MaulLogic.ACTION_SLAM);
            prevSneak = sneak;
        } else {
            if (flySent) {
                send(MaulLogic.ACTION_FLY_STOP);
                flySent = false;
            }
            prevSneak = false;
        }
    }

    private static void endTick(MinecraftClient client) {
        ClientPlayerEntity p = client.player;
        MaulHud.tick();
        if (p != null) {
            boolean holding = !TempestMaulItem.held(p).isEmpty();
            while (net.resonite.shield.client.KeyEdge.consume(thunderKey)) if (holding) send(MaulLogic.ACTION_THUNDER);
            while (net.resonite.shield.client.KeyEdge.consume(slamKey)) if (holding) send(MaulLogic.ACTION_SLAM);
        }
        if (client.world == null) return;
        Set<Integer> alive = new HashSet<>();
        for (AbstractClientPlayerEntity pl : client.world.getPlayers()) {
            MaulAnimations.updateLoop(pl);
            MaulFx.tick(pl);
            alive.add(pl.getId());
        }
        MaulFx.prune(alive);
    }

    private static void send(int action) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(action);
        ClientPlayNetworking.send(MaulPackets.C2S_ACTION, buf);
    }
}
