package net.speedster.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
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
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.speedster.SpeedsterConfig;
import net.speedster.client.anim.SpeedsterAnimations;
import net.speedster.client.render.BlitzHud;
import net.speedster.client.render.BlitzWorldRenderer;
import net.speedster.client.render.GogglesFeature;
import net.speedster.client.render.GogglesItemRenderer;
import net.speedster.item.GogglesItem;
import net.speedster.logic.BlitzState;
import net.speedster.network.SpeedsterNet;
import net.speedster.registry.SpeedsterItems;
import net.speedster.registry.SpeedsterSounds;
import net.tempestmaul.client.render.CameraShake;
import org.lwjgl.glfw.GLFW;

/**
 * 조작: X(바꿀 수 있음) = 블리츠 켜기/끄기 (혈청을 맞은 뒤에만).
 * 블리츠 중: 몹을 때리면 딜레이 타격(끌 때 한꺼번에), 허공 좌클릭 = 멈춘 투사체 되돌리기,
 * 빈손 우클릭(블록이 아닌 곳) = 투사체 회수 / 몹·아이템 안아 옮기기·내려놓기, 벽을 향해 달리면 벽 달리기, 물 위 달리기.
 */
public class SpeedsterClient implements ClientModInitializer {
    public static KeyBinding blitzKey;
    private static boolean prevAttack, stepSet;

    private static void send(int op) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeVarInt(op);
        ClientPlayNetworking.send(SpeedsterNet.C2S, b);
    }

    @Override
    public void onInitializeClient() {
        blitzKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.hero_arsenal.blitz", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_X, "category.hero_arsenal.speedster"));
        BuiltinItemRendererRegistry.INSTANCE.register(SpeedsterItems.SPEEDSTER_GOGGLES, new GogglesItemRenderer());
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
            if (renderer instanceof PlayerEntityRenderer pr) helper.register(new GogglesFeature(pr));
        });
        HudRenderCallback.EVENT.register(BlitzHud::render);
        WorldRenderEvents.LAST.register(BlitzWorldRenderer::render);
        SpeedsterAnimations.init();

        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> {
            BlitzState.CLIENT_ACTIVE.clear();
            BlitzState.CLIENT_POWER.clear();
            BlitzState.CLIENT_CARRIED.clear();
            SpeedsterClientState.MARKS.clear();
            SpeedsterClientState.CARRYING.clear();
            SpeedsterClientState.TRAILS.clear();
        });
        ClientPlayNetworking.registerGlobalReceiver(SpeedsterNet.S2C_STATE, (client, handler, buf, sender) -> {
            int id = buf.readVarInt();
            boolean power = buf.readBoolean(), active = buf.readBoolean();
            client.execute(() -> {
                if (power) BlitzState.CLIENT_POWER.add(id); else BlitzState.CLIENT_POWER.remove(id);
                boolean was = BlitzState.CLIENT_ACTIVE.contains(id);
                if (active) BlitzState.CLIENT_ACTIVE.add(id); else BlitzState.CLIENT_ACTIVE.remove(id);
                if (client.player != null && id == client.player.getId() && active && !was && client.world != null) {
                    SpeedsterClientState.activatedAt = client.world.getTime();
                }
                if (!active) SpeedsterClientState.TRAILS.remove(id);
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(SpeedsterNet.S2C_MARK, (client, handler, buf, sender) -> {
            int id = buf.readVarInt(), hits = buf.readVarInt();
            client.execute(() -> {
                if (hits <= 0) SpeedsterClientState.MARKS.remove(id); else SpeedsterClientState.MARKS.put(id, hits);
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(SpeedsterNet.S2C_CARRY, (client, handler, buf, sender) -> {
            int id = buf.readVarInt();
            boolean carried = buf.readBoolean();
            int carrier = buf.readVarInt();
            client.execute(() -> {
                if (carried) {
                    BlitzState.CLIENT_CARRIED.add(id);
                    SpeedsterClientState.CARRYING.put(carrier, id);
                } else {
                    BlitzState.CLIENT_CARRIED.remove(id);
                    SpeedsterClientState.CARRYING.remove(carrier, id);
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(SpeedsterNet.S2C_FX, (client, handler, buf, sender) -> {
            int id = buf.readVarInt(), type = buf.readVarInt();
            Vec3d at = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
            client.execute(() -> onFx(client, id, type, at));
        });

        ClientTickEvents.START_CLIENT_TICK.register(SpeedsterClient::input);
        ClientTickEvents.END_CLIENT_TICK.register(SpeedsterClient::endTick);
    }

    private static void onFx(MinecraftClient c, int id, int type, Vec3d at) {
        if (c.world == null) return;
        Entity e = c.world.getEntityById(id);
        AbstractClientPlayerEntity p = e instanceof AbstractClientPlayerEntity ap ? ap : null;
        boolean me = c.player != null && id == c.player.getId();
        switch (type) {
            case SpeedsterNet.FX_AWAKEN -> {
                if (me) {
                    SpeedsterClientState.awakenTicks = 50;
                    CameraShake.add(0.5f);
                }
                for (int i = 0; i < 40; i++) {
                    c.world.addParticle(ParticleTypes.ELECTRIC_SPARK, at.x + (c.world.random.nextDouble() - 0.5), at.y + c.world.random.nextDouble() * 2,
                            at.z + (c.world.random.nextDouble() - 0.5), (c.world.random.nextDouble() - 0.5) * 0.5, 0.2, (c.world.random.nextDouble() - 0.5) * 0.5);
                }
            }
            case SpeedsterNet.FX_ON -> {
                if (p != null && GogglesItem.wearing(p)) SpeedsterAnimations.play(p, "goggles");
                if (me) CameraShake.add(0.2f);
            }
            case SpeedsterNet.FX_OFF -> { if (me) CameraShake.add(0.15f); }
            case SpeedsterNet.FX_BURST -> {
                if (c.player != null) {
                    double d = c.player.getPos().distanceTo(at);
                    if (d < 16) CameraShake.add(0.25f * (float) (1 - d / 16));
                }
            }
            case SpeedsterNet.FX_DEFLECT -> { if (p != null) SpeedsterAnimations.play(p, "deflect"); }
            case SpeedsterNet.FX_CATCH, SpeedsterNet.FX_CARRY -> { if (p != null) SpeedsterAnimations.play(p, "catch"); }
            default -> { }
        }
    }

    /** 틱 시작: 키 입력 */
    private static void input(MinecraftClient c) {
        ClientPlayerEntity p = c.player;
        if (p == null || c.world == null) return;
        boolean toggle = false;
        while (net.resonite.shield.client.KeyEdge.consume(blitzKey)) toggle = true;
        if (toggle && c.currentScreen == null) {
            if (BlitzState.CLIENT_POWER.contains(p.getId())) send(SpeedsterNet.OP_TOGGLE);
            else p.sendMessage(Text.translatable("message.speedster.no_power"), true);
        }
        boolean active = BlitzState.CLIENT_ACTIVE.contains(p.getId());
        boolean atk = c.options.attackKey.isPressed();
        if (active && c.currentScreen == null) {
            // 허공(생물이 아닌 곳) 좌클릭 → 멈춘 투사체 되돌리기 (블록 캐기·공격은 그대로)
            if (atk && !prevAttack && (c.crosshairTarget == null || c.crosshairTarget.getType() != HitResult.Type.ENTITY)) send(SpeedsterNet.OP_DEFLECT);
            // 빈손 + 블록이 아닌 곳 우클릭 → 회수·안아 옮기기
            if (p.getMainHandStack().isEmpty() && (c.crosshairTarget == null || c.crosshairTarget.getType() != HitResult.Type.BLOCK)) {
                boolean use = false;
                while (c.options.useKey.wasPressed()) use = true;
                if (use) send(SpeedsterNet.OP_USE);
            }
        }
        prevAttack = atk;
    }

    /** 틱 끝: 몸 기동(벽 달리기·턱 넘기), 잔상 기록, 소리, 스파크 */
    private static void endTick(MinecraftClient c) {
        if (c.world == null) return;
        long now = c.world.getTime();
        if (SpeedsterClientState.awakenTicks > 0) {
            int k = SpeedsterClientState.awakenTicks--;
            if (c.player != null && k % Math.max(3, k / 4) == 0) c.player.playSound(SpeedsterSounds.HEARTBEAT, 0.6f, 1.0f + (50 - k) * 0.008f);
        }
        ClientPlayerEntity me = c.player;
        if (me != null) {
            boolean active = BlitzState.CLIENT_ACTIVE.contains(me.getId());
            if (active) {
                me.setStepHeight(SpeedsterConfig.STEP_HEIGHT);
                stepSet = true;
                // 벽 달리기: 벽을 향해 달리면 위로
                if (me.horizontalCollision && me.input.movementForward > 0 && !me.isSneaking()) {
                    Vec3d v = me.getVelocity();
                    me.setVelocity(v.x, SpeedsterConfig.WALL_RUN, v.z);
                    me.fallDistance = 0;
                }
                double speed = Math.hypot(me.getVelocity().x, me.getVelocity().z);
                if (now % 18 == 0) me.playSound(SpeedsterSounds.HEARTBEAT, 0.35f, 0.9f);
                if (!GogglesItem.wearing(me) && speed > 0.25) {
                    boolean weather = c.world.isRaining() && c.world.isSkyVisible(me.getBlockPos());
                    float k = (float) MathHelper.clamp((speed - 0.25) / 0.45, 0, 1) * (weather ? 1.6f : 1f);
                    CameraShake.add(0.025f * k);
                    if (now % 12 == 0) me.playSound(SpeedsterSounds.WIND, 0.5f * Math.min(1f, k), 0.9f + c.world.random.nextFloat() * 0.2f);
                    // 시야를 스치는 바람
                    Vec3d look = me.getRotationVec(1f);
                    for (int i = 0; i < (int) (3 * k) + 1; i++) {
                        Vec3d at = me.getEyePos().add(look.multiply(2.5)).add((c.world.random.nextDouble() - 0.5) * 3, (c.world.random.nextDouble() - 0.5) * 2, (c.world.random.nextDouble() - 0.5) * 3);
                        c.world.addParticle(ParticleTypes.CLOUD, at.x, at.y, at.z, -look.x * 0.6, -look.y * 0.6, -look.z * 0.6);
                    }
                }
            } else if (stepSet) {
                me.setStepHeight(0.6f);
                stepSet = false;
            }
            // 혈청 투여 중: 심장 박동이 점점 빨라짐
            if (me.isUsingItem() && me.getActiveItem().isOf(SpeedsterItems.SPEEDSTER_SERUM)) {
                int used = me.getItemUseTime();
                int interval = Math.max(3, 12 - used / 3);
                if (used % interval == 0) me.playSound(SpeedsterSounds.HEARTBEAT, 0.5f + used * 0.01f, 0.9f + used * 0.012f);
            }
        }
        for (AbstractClientPlayerEntity pl : c.world.getPlayers()) {
            SpeedsterAnimations.updateLoop(pl);
            if (!BlitzState.CLIENT_ACTIVE.contains(pl.getId())) continue;
            double speed = Math.hypot(pl.getVelocity().x, pl.getVelocity().z);
            if (speed > 0.15 || pl != me) SpeedsterClientState.snapshot(pl, now);
            if (speed > 0.2 && c.world.random.nextFloat() < 0.6f) {
                c.world.addParticle(ParticleTypes.ELECTRIC_SPARK, pl.getX() + (c.world.random.nextDouble() - 0.5) * 0.6, pl.getY() + c.world.random.nextDouble() * 1.8,
                        pl.getZ() + (c.world.random.nextDouble() - 0.5) * 0.6, 0, 0, 0);
            }
            if (speed > 0.35 && now % 6 == 0 && pl != me) {
                c.world.playSound(pl.getX(), pl.getY(), pl.getZ(), SpeedsterSounds.WHOOSH, SoundCategory.PLAYERS, 0.5f, 1.1f, false);
            }
        }
        SpeedsterClientState.TRAILS.keySet().removeIf(id -> !BlitzState.CLIENT_ACTIVE.contains(id));
        SpeedsterClientState.MARKS.keySet().removeIf(id -> c.world.getEntityById(id) == null);
    }
}
