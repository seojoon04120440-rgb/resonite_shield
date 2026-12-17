package net.skyhawk.client.render;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.orbitbands.client.render.ModRenderLayers;
import net.skyhawk.SkyhawkMod;
import net.skyhawk.client.geo.Geo;
import net.skyhawk.client.geo.V3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.function.Consumer;

/**
 * Geo 도형을 마인크래프트 버텍스로.
 * 한 번 계산한 도형은 Baked(레이어별 float 배열)로 구워 두고 매 프레임 그대로 쏟는다 — 자세가 같으면 다시 계산하지 않는다.
 * 즉시 모드 버퍼는 레이어를 바꾸면 앞 버퍼가 닫히므로 레이어별로 차례로 쏟는다.
 */
public final class GeoRender {
    private GeoRender() {}

    public static final Identifier TEX = SkyhawkMod.id("textures/entity/skyhawk_wings.png");
    private static final float TW = 64f;
    /** 단단한 면·발광 면: 꼭짓점마다 x y z u v nx ny nz color */
    private static final int SV = 9;
    /** 가산 면: x y z color */
    private static final int AV = 4;

    public static final class Baked {
        float[] solid = new float[SV * 4 * 64], glow = new float[SV * 4 * 8], add = new float[AV * 4 * 8];
        int ns, ng, na;

        private float[] grow(float[] a, int need) {
            if (need <= a.length) return a;
            float[] b = new float[Math.max(need, a.length * 2)];
            System.arraycopy(a, 0, b, 0, a.length);
            return b;
        }

        void quad(V3 a, V3 b, V3 c, V3 d, float[] uv, int layer, int c0, int c1, int c2, int c3) {
            V3[] ps = {a, b, c, d};
            int[] cs = {c0, c1, c2, c3};
            if (layer == Geo.ADD) {
                add = grow(add, na + AV * 4);
                for (int i = 0; i < 4; i++) {
                    add[na++] = (float) ps[i].x;
                    add[na++] = (float) ps[i].y;
                    add[na++] = (float) ps[i].z;
                    add[na++] = Float.intBitsToFloat(cs[i]);
                }
                return;
            }
            V3 n = c.sub(a).cross(d.sub(b)).norm();
            float[] arr;
            int k;
            if (layer == Geo.GLOW) {
                glow = grow(glow, ng + SV * 4);
                arr = glow;
                k = ng;
                ng += SV * 4;
            } else {
                solid = grow(solid, ns + SV * 4);
                arr = solid;
                k = ns;
                ns += SV * 4;
            }
            for (int i = 0; i < 4; i++) {
                arr[k++] = (float) ps[i].x;
                arr[k++] = (float) ps[i].y;
                arr[k++] = (float) ps[i].z;
                arr[k++] = uv[i * 2] / TW;
                arr[k++] = uv[i * 2 + 1] / TW;
                arr[k++] = (float) n.x;
                arr[k++] = (float) n.y;
                arr[k++] = (float) n.z;
                arr[k++] = Float.intBitsToFloat(cs[i]);
            }
        }
    }

    public static Baked bake(Consumer<Geo.Sink> build) {
        Baked b = new Baked();
        build.accept(b::quad);
        return b;
    }

    public static void draw(MatrixStack m, VertexConsumerProvider vcp, int light, int overlay, Baked b) {
        Matrix4f pos = m.peek().getPositionMatrix();
        Matrix3f nrm = m.peek().getNormalMatrix();
        if (b.ns > 0) emit(vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(TEX)), pos, nrm, b.solid, b.ns, light, overlay);
        if (b.ng > 0) emit(vcp.getBuffer(RenderLayer.getEyes(TEX)), pos, nrm, b.glow, b.ng, 0xF000F0, overlay);
        if (b.na > 0) {
            VertexConsumer vc = vcp.getBuffer(ModRenderLayers.ENERGY_RIBBON);
            float[] a = b.add;
            for (int k = 0; k < b.na; k += AV) {
                int col = Float.floatToRawIntBits(a[k + 3]);
                vc.vertex(pos, a[k], a[k + 1], a[k + 2]).color(((col >> 16) & 255) / 255f, ((col >> 8) & 255) / 255f, (col & 255) / 255f,
                        ((col >>> 24) & 255) / 255f).next();
            }
        }
    }

    /**
     * 두 자세(틱 시작·끝)로 구운 도형 사이를 꼭짓점마다 보간해서 그린다 — 도형 계산은 틱당 한 번, 움직임은 프레임마다 부드럽게.
     * 꼭짓점 수가 다르면(펼침 시작 등) b 만 그린다.
     */
    public static void drawLerp(MatrixStack m, VertexConsumerProvider vcp, int light, int overlay, Baked a, Baked b, float t) {
        if (a == b || a.ns != b.ns || a.ng != b.ng || a.na != b.na) {
            draw(m, vcp, light, overlay, b);
            return;
        }
        Matrix4f pos = m.peek().getPositionMatrix();
        Matrix3f nrm = m.peek().getNormalMatrix();
        if (b.ns > 0) emitLerp(vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(TEX)), pos, nrm, a.solid, b.solid, b.ns, t, light, overlay);
        if (b.ng > 0) emitLerp(vcp.getBuffer(RenderLayer.getEyes(TEX)), pos, nrm, a.glow, b.glow, b.ng, t, 0xF000F0, overlay);
        if (b.na > 0) {
            VertexConsumer vc = vcp.getBuffer(ModRenderLayers.ENERGY_RIBBON);
            float[] x = a.add, y = b.add;
            for (int k = 0; k < b.na; k += AV) {
                int col = Float.floatToRawIntBits(y[k + 3]);
                vc.vertex(pos, x[k] + (y[k] - x[k]) * t, x[k + 1] + (y[k + 1] - x[k + 1]) * t, x[k + 2] + (y[k + 2] - x[k + 2]) * t)
                        .color(((col >> 16) & 255) / 255f, ((col >> 8) & 255) / 255f, (col & 255) / 255f, ((col >>> 24) & 255) / 255f).next();
            }
        }
    }

    private static void emitLerp(VertexConsumer vc, Matrix4f pos, Matrix3f nrm, float[] a, float[] b, int n, float t, int light, int overlay) {
        for (int k = 0; k < n; k += SV) {
            int col = Float.floatToRawIntBits(b[k + 8]);
            vc.vertex(pos, a[k] + (b[k] - a[k]) * t, a[k + 1] + (b[k + 1] - a[k + 1]) * t, a[k + 2] + (b[k + 2] - a[k + 2]) * t)
                    .color((col >> 16) & 255, (col >> 8) & 255, col & 255, (col >>> 24) & 255)
                    .texture(b[k + 3], b[k + 4]).overlay(overlay).light(light)
                    .normal(nrm, a[k + 5] + (b[k + 5] - a[k + 5]) * t, a[k + 6] + (b[k + 6] - a[k + 6]) * t, a[k + 7] + (b[k + 7] - a[k + 7]) * t).next();
        }
    }

    private static void emit(VertexConsumer vc, Matrix4f pos, Matrix3f nrm, float[] a, int n, int light, int overlay) {
        for (int k = 0; k < n; k += SV) {
            int col = Float.floatToRawIntBits(a[k + 8]);
            vc.vertex(pos, a[k], a[k + 1], a[k + 2]).color((col >> 16) & 255, (col >> 8) & 255, col & 255, (col >>> 24) & 255)
                    .texture(a[k + 3], a[k + 4]).overlay(overlay).light(light).normal(nrm, a[k + 5], a[k + 6], a[k + 7]).next();
        }
    }

    /** 매 프레임 바뀌는 도형 (불꽃·총구 섬광·팬 날 등): 굽고 바로 그린다 */
    public static void draw(MatrixStack m, VertexConsumerProvider vcp, int light, int overlay, Consumer<Geo.Sink> build) {
        draw(m, vcp, light, overlay, bake(build));
    }

    public static void draw(MatrixStack m, VertexConsumerProvider vcp, int light, Consumer<Geo.Sink> build) {
        draw(m, vcp, light, OverlayTexture.DEFAULT_UV, build);
    }

    public static void draw(MatrixStack m, VertexConsumerProvider vcp, int light, Baked b) {
        draw(m, vcp, light, OverlayTexture.DEFAULT_UV, b);
    }
}
