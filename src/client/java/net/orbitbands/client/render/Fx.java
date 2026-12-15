package net.orbitbands.client.render;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/**
 * 가산 합성 도형 그리기 도우미 (POSITION_COLOR 사각형).
 * 좌표는 모두 "행렬 원점 기준" 값으로 넘긴다.
 */
public final class Fx {
    private Fx() {}

    public static void v(VertexConsumer vc, Matrix4f m, Vec3d p, float[] c, float a) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(c[0], c[1], c[2], Math.max(0f, Math.min(1f, a))).next();
    }

    /** 축(axis)에 수직인 면에 놓인 고리 띠. 바깥·안쪽 가장자리 알파를 따로 준다. */
    public static void annulus(VertexConsumer vc, Matrix4f m, Vec3d c, Vec3d axis, double r, double w,
                               float[] rgb, float aIn, float aOut, int seg, double phase) {
        Vec3d[] b = basis(axis);
        double rin = Math.max(0, r - w);
        for (int i = 0; i < seg; i++) {
            double a0 = phase + Math.PI * 2 * i / seg, a1 = phase + Math.PI * 2 * (i + 1) / seg;
            Vec3d d0 = b[0].multiply(Math.cos(a0)).add(b[1].multiply(Math.sin(a0)));
            Vec3d d1 = b[0].multiply(Math.cos(a1)).add(b[1].multiply(Math.sin(a1)));
            v(vc, m, c.add(d0.multiply(rin)), rgb, aIn);
            v(vc, m, c.add(d0.multiply(r)), rgb, aOut);
            v(vc, m, c.add(d1.multiply(r)), rgb, aOut);
            v(vc, m, c.add(d1.multiply(rin)), rgb, aIn);
        }
    }

    /** 가운데가 밝고 가장자리가 0 인 고리 (부드러운 빛의 띠). */
    public static void softRing(VertexConsumer vc, Matrix4f m, Vec3d c, Vec3d axis, double r, double halfW,
                                float[] rgb, float alpha, int seg, double phase) {
        annulus(vc, m, c, axis, r, halfW, rgb, 0f, alpha, seg, phase);
        annulus(vc, m, c, axis, r + halfW, halfW, rgb, alpha, 0f, seg, phase);
    }

    /** 카메라를 향하는 얇은 띠 a→b. cam 은 원점 기준 카메라 위치. */
    public static void strip(VertexConsumer vc, Matrix4f m, Vec3d a, Vec3d b, Vec3d cam, double hw,
                             float[] rgb, float aA, float aB) {
        Vec3d dir = b.subtract(a);
        Vec3d side = dir.crossProduct(a.add(b).multiply(0.5).subtract(cam));
        if (side.lengthSquared() < 1.0E-10) return;
        side = side.normalize().multiply(hw);
        v(vc, m, a.subtract(side), rgb, 0f); v(vc, m, a, rgb, aA); v(vc, m, b, rgb, aB); v(vc, m, b.subtract(side), rgb, 0f);
        v(vc, m, a, rgb, aA); v(vc, m, a.add(side), rgb, 0f); v(vc, m, b.add(side), rgb, 0f); v(vc, m, b, rgb, aB);
    }

    /** 카메라를 향하는 둥근 빛 덩어리 (팔각형 부채꼴). */
    public static void glowBall(VertexConsumer vc, Matrix4f m, Vec3d c, Vec3d cam, double r, float[] rgb, float a) {
        Vec3d view = c.subtract(cam);
        if (view.lengthSquared() < 1.0E-8) return;
        annulus(vc, m, c, view.normalize(), r, r, rgb, a, 0f, 10, 0);
    }

    /** 축에 수직인 두 단위 벡터. */
    public static Vec3d[] basis(Vec3d axis) {
        Vec3d n = axis.normalize();
        Vec3d up = Math.abs(n.y) > 0.95 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0);
        Vec3d a = n.crossProduct(up).normalize();
        Vec3d b = a.crossProduct(n).normalize();
        return new Vec3d[]{a, b};
    }
}
