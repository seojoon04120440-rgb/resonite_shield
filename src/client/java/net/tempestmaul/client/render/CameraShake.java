package net.tempestmaul.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

/**
 * 화면 흔들림 (슬램 착지, 가까운 벼락, 강타, 받기). trauma 를 더하면 제곱에 비례해 흔들리고 점점 가라앉는다.
 * GameRendererMixin 이 시점 기울이기 직전에 apply 를 부른다.
 */
public final class CameraShake {
    private CameraShake() {}

    private static float trauma;
    private static long lastNanos;

    public static void add(float amount) {
        trauma = Math.min(1f, trauma + amount);
    }

    /** 위치 기준: 가까울수록 크게. */
    public static void addAt(Vec3d where, float amount, double range) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.player == null) return;
        double d = c.player.getPos().distanceTo(where);
        if (d > range) return;
        add(amount * (float) (1.0 - d / range));
    }

    public static void apply(MatrixStack matrices, float tickDelta) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0f : Math.min(0.1f, (now - lastNanos) / 1.0E9f);
        lastNanos = now;
        if (trauma <= 0.001f) {
            trauma = 0f;
            return;
        }
        if (!MinecraftClient.getInstance().options.getDistortionEffectScale().getValue().equals(0.0)) {
            float s = trauma * trauma;
            double t = now / 1.0E9;
            float pitch = (float) (Math.sin(t * 47.0) + Math.sin(t * 31.0) * 0.5) * 2.2f * s;
            float yaw = (float) (Math.sin(t * 53.0 + 1.3) + Math.sin(t * 29.0) * 0.5) * 2.2f * s;
            float roll = (float) Math.sin(t * 41.0 + 2.1) * 2.6f * s;
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pitch));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(roll));
        }
        trauma = Math.max(0f, trauma - dt * 1.6f);
    }
}
