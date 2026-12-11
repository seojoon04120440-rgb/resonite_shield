package net.resonite.shield.client.render;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import net.resonite.shield.entity.ResoniteShieldEntity;
import org.joml.Matrix4f;

import java.util.List;

/**
 * 날아가는 방패 뒤의 에너지 리본 잔상.
 * 지난 위치들을 이은 경로를 따라 청록·보라 두 가닥이 나선으로 꼬이며 따라오고, 가운데에 흰 심선이 하나 있다.
 * 각 가닥은 카메라를 향한 띠(billboard)이고, 가장자리 알파 0 → 가운데 알파 최대로 그려
 * 가산 합성에서 부드럽게 번지는 빛처럼 보인다.
 */
public final class EnergyRibbonRenderer {
    private EnergyRibbonRenderer() {}

    private static final float[] CYAN = {0.30f, 0.85f, 1.00f};
    private static final float[] VIOLET = {0.72f, 0.38f, 1.00f};
    private static final float[] CORE = {0.85f, 0.95f, 1.00f};

    public static void render(ResoniteShieldEntity entity, float tickDelta, MatrixStack matrices,
                              VertexConsumerProvider vcp, Vec3d cameraPos) {
        List<Vec3d> path = entity.getTrailPoints(tickDelta);
        if (path.size() < 3) return;

        Vec3d origin = entity.getLerpedPos(tickDelta); // 렌더 행렬의 원점
        Matrix4f mat = matrices.peek().getPositionMatrix();
        VertexConsumer vc = vcp.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        float time = entity.age + tickDelta;
        boolean returning = entity.isReturning();

        float[] first = returning ? VIOLET : CYAN;
        float[] second = returning ? CYAN : VIOLET;
        strand(vc, mat, path, origin, cameraPos, time, 0.0, 0.27, 0.17, first, 0.85f);
        strand(vc, mat, path, origin, cameraPos, time, Math.PI, 0.27, 0.17, second, 0.85f);
        strand(vc, mat, path, origin, cameraPos, time, 0.0, 0.0, 0.07, CORE, 0.55f);
    }

    /**
     * @param phase0  나선 시작 각
     * @param radius  경로 중심에서 떨어진 거리 (0 이면 경로 위)
     * @param width   머리 쪽 반폭 (꼬리로 갈수록 가늘어짐)
     */
    private static void strand(VertexConsumer vc, Matrix4f mat, List<Vec3d> path, Vec3d origin, Vec3d cam,
                               float time, double phase0, double radius, double width, float[] rgb, float maxAlpha) {
        int n = path.size();
        Vec3d[] center = new Vec3d[n];
        Vec3d[] tangent = new Vec3d[n];

        for (int i = 0; i < n; i++) {
            Vec3d t = i == 0 ? path.get(0).subtract(path.get(1)) : path.get(i - 1).subtract(path.get(i));
            if (t.lengthSquared() < 1.0E-8) t = new Vec3d(0, 0, 1);
            t = t.normalize();
            tangent[i] = t;

            Vec3d up = Math.abs(t.y) > 0.95 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0);
            Vec3d side = t.crossProduct(up).normalize();
            Vec3d up2 = side.crossProduct(t).normalize();
            float f = i / (float) (n - 1);
            double phase = phase0 + time * 0.55 + i * 0.55;
            double r = radius * (1.0 - 0.35 * f);
            center[i] = path.get(i).add(side.multiply(Math.cos(phase) * r)).add(up2.multiply(Math.sin(phase) * r));
        }

        for (int i = 0; i < n - 1; i++) {
            float f0 = i / (float) (n - 1), f1 = (i + 1) / (float) (n - 1);
            float a0 = alpha(f0, maxAlpha), a1 = alpha(f1, maxAlpha);
            Vec3d s0 = billboardSide(center[i], tangent[i], cam).multiply(lerp(width, 0.02, f0));
            Vec3d s1 = billboardSide(center[i + 1], tangent[i + 1], cam).multiply(lerp(width, 0.02, f1));

            Vec3d c0 = center[i].subtract(origin), c1 = center[i + 1].subtract(origin);
            // 왼쪽 절반 (가장자리 0 → 가운데 a)
            v(vc, mat, c0.subtract(s0), rgb, 0f);
            v(vc, mat, c0, rgb, a0);
            v(vc, mat, c1, rgb, a1);
            v(vc, mat, c1.subtract(s1), rgb, 0f);
            // 오른쪽 절반
            v(vc, mat, c0, rgb, a0);
            v(vc, mat, c0.add(s0), rgb, 0f);
            v(vc, mat, c1.add(s1), rgb, 0f);
            v(vc, mat, c1, rgb, a1);
        }
    }

    private static Vec3d billboardSide(Vec3d point, Vec3d tangent, Vec3d cam) {
        Vec3d view = point.subtract(cam);
        Vec3d side = tangent.crossProduct(view);
        return side.lengthSquared() < 1.0E-8 ? new Vec3d(0, 1, 0) : side.normalize();
    }

    private static float alpha(float f, float max) {
        float head = Math.min(1f, f * 6f + 0.35f);       // 방패 바로 뒤는 살짝 약하게 시작
        return (float) (Math.pow(1.0 - f, 1.6) * head * max);
    }

    private static double lerp(double a, double b, float t) {
        return a + (b - a) * t;
    }

    private static void v(VertexConsumer vc, Matrix4f mat, Vec3d p, float[] rgb, float a) {
        vc.vertex(mat, (float) p.x, (float) p.y, (float) p.z).color(rgb[0], rgb[1], rgb[2], a).next();
    }
}
