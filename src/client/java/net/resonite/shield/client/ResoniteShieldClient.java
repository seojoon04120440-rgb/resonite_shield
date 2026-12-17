package net.resonite.shield.client;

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
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.item.ModelPredicateProviderRegistry;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.resonite.shield.ShieldConfig;
import net.resonite.shield.client.aim.AimAssist;
import net.resonite.shield.client.aim.AimAssistRenderer;
import net.resonite.shield.client.anim.FirstPersonFx;
import net.resonite.shield.client.anim.ShieldAnimations;
import net.resonite.shield.client.render.ResoniteShieldEntityRenderer;
import net.resonite.shield.client.render.ResoniteShieldItemRenderer;
import net.resonite.shield.client.render.ShieldBackFeatureRenderer;
import net.resonite.shield.item.ResoniteShieldItem;
import net.resonite.shield.logic.ShieldActions;
import net.resonite.shield.network.ModPackets;
import net.resonite.shield.registry.ModEntities;
import net.resonite.shield.registry.ModItems;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.Set;

public class ResoniteShieldClient implements ClientModInitializer {
    public static KeyBinding throwKey;
    public static KeyBinding bashKey;
    public static KeyBinding aimKey;

    /** 서버가 알려 준 "등에 방패를 멘" 플레이어 엔티티 id. */
    public static final Set<Integer> STOWED_PLAYERS = new HashSet<>();

    @Override
    public void onInitializeClient() {
        net.resonite.shield.client.tab.HeroTabClient.register();
        // 키 직접 읽기용 틱 카운터 (가장 먼저 등록되어 모든 START 틱보다 앞선다)
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.START_CLIENT_TICK.register(c -> KeyEdge.tick++);
        // ── 렌더러 ──
        EntityRendererRegistry.register(ModEntities.RESONITE_SHIELD, ResoniteShieldEntityRenderer::new);
        BuiltinItemRendererRegistry.INSTANCE.register(ModItems.RESONITE_SHIELD, new ResoniteShieldItemRenderer());
        ModelPredicateProviderRegistry.register(ModItems.RESONITE_SHIELD, new Identifier("blocking"),
                (stack, world, entity, seed) -> entity != null && entity.isUsingItem() && entity.getActiveItem() == stack
                        && !ResoniteShieldItem.isThrown(stack) ? 1.0f : 0.0f);
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((entityType, entityRenderer, helper, context) -> {
            if (entityRenderer instanceof PlayerEntityRenderer playerRenderer) {
                helper.register(new ShieldBackFeatureRenderer(playerRenderer));
            }
        });

        // ── 키 ──
        throwKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.resonite_shield.throw", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, "category.resonite_shield"));
        bashKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.resonite_shield.bash", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, "category.resonite_shield"));
        aimKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.resonite_shield.aim_assist", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, "category.resonite_shield"));

        // ── 조준 보조 ──
        WorldRenderEvents.LAST.register(AimAssistRenderer::renderWorld);
        HudRenderCallback.EVENT.register(AimAssistRenderer::renderHud);

        // ── 모션 ──
        ShieldAnimations.init();

        // ── 네트워크 ──
        ClientPlayNetworking.registerGlobalReceiver(ModPackets.S2C_ANIMATION, (client, handler, buf, responseSender) -> {
            int entityId = buf.readVarInt();
            int animation = buf.readVarInt();
            boolean leftArm = buf.readBoolean();
            client.execute(() -> {
                if (client.world == null) return;
                Entity e = client.world.getEntityById(entityId);
                if (e instanceof AbstractClientPlayerEntity player) {
                    ShieldAnimations.playAction(player, animation, leftArm);
                    if (player == client.player) FirstPersonFx.onLocalAction(animation);
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(ModPackets.S2C_STOWED, (client, handler, buf, responseSender) -> {
            int entityId = buf.readVarInt();
            boolean stowed = buf.readBoolean();
            client.execute(() -> {
                if (stowed) STOWED_PLAYERS.add(entityId); else STOWED_PLAYERS.remove(entityId);
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> STOWED_PLAYERS.clear());

        // ── 입력 ──
        ClientTickEvents.START_CLIENT_TICK.register(ResoniteShieldClient::interceptGuardAttack);
        ClientTickEvents.END_CLIENT_TICK.register(ResoniteShieldClient::endTick);
    }

    /**
     * 방어 중 좌클릭.
     * 바닐라는 아이템을 쓰는 동안 좌클릭 입력을 그냥 버리므로, 그보다 먼저(틱 시작) 가로챈다.
     * 조준한 곳에 가까운 적이 있으면 쉴드 배시, 아니면 투척.
     */
    private static void interceptGuardAttack(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.currentScreen != null || !ResoniteShieldItem.isGuarding(player)) return;

        boolean pressed = false;
        while (client.options.attackKey.wasPressed()) pressed = true;
        if (!pressed) return;

        HitResult hit = client.crosshairTarget;
        boolean closeTarget = hit != null && hit.getType() == HitResult.Type.ENTITY
                && ((EntityHitResult) hit).getEntity().squaredDistanceTo(player)
                <= (ShieldConfig.BASH_RANGE + 1.0) * (ShieldConfig.BASH_RANGE + 1.0);
        sendAction(closeTarget ? ShieldActions.ACTION_BASH : ShieldActions.ACTION_THROW_OR_RECALL);
    }

    private static void endTick(MinecraftClient client) {
        if (client.player != null) {
            while (net.resonite.shield.client.KeyEdge.consume(throwKey)) sendAction(ShieldActions.ACTION_THROW_OR_RECALL);
            while (net.resonite.shield.client.KeyEdge.consume(bashKey)) sendAction(ShieldActions.ACTION_BASH);
            while (net.resonite.shield.client.KeyEdge.consume(aimKey)) {
                AimAssist.enabled = !AimAssist.enabled;
                client.player.sendMessage(Text.translatable(AimAssist.enabled
                        ? "message.resonite_shield.aim_on" : "message.resonite_shield.aim_off"), true);
            }
        }
        AimAssist.tick(client);
        if (client.world != null) {
            for (AbstractClientPlayerEntity p : client.world.getPlayers()) {
                ShieldAnimations.updateGuard(p);
            }
        }
    }

    private static void sendAction(int action) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(action);
        ClientPlayNetworking.send(ModPackets.C2S_ACTION, buf);
    }
}
