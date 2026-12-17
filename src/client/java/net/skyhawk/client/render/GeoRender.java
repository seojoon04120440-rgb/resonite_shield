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

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Geo 도형을 마인크래프트 버텍스로. 레이어마다 모았다가 한 레이어씩 차례로 쏟는다
 * (즉시 모드 버퍼는 레이어를 바꾸면 앞 버퍼가 닫히므로 섞어 쓰지 않는다).
 */
public final class GeoRender {
    private GeoRender() {}

    public static final Identifier TEX = SkyhawkMod.id("textures/entity/skyhawk_wings.png");
    private static final float TW = 64f;

    private record Q(V3 a, V3 b, V3 c, V3 d, float[] uv, int layer, int c0, int c1, int c2, int c3) {}

    /** 그리기: build 가 Sink 에 도형을 보내면 matrix 기준으로 그린다. light 는 단단한 면 조명. */
    public static void draw(MatrixStack m, VertexConsumerProvider vcp, int light, int overlay, Consumer<Geo.Sink> build) {
        List<Q> qs = new ArrayList<>(512);
        build.accept((a, b, c, d, uv, layer, c0, c1, c2, c3) -> qs.add(new Q(a, b, c, d, uv, layer, c0, c1, c2, c3)));
        Matrix4f pos = m.peek().getPositionMatrix();
        Matrix3f nrm = m.peek().getNormalMatrix();
        for (int layer = 0; layer <= 2; layer++) {
            VertexConsumer vc = null;
            for (Q q : qs) {
                if (q.layer != layer) continue;
                if (vc == null) vc = vcp.getBuffer(switch (layer) {
                    case Geo.SOLID -> RenderLayer.getEntityCutoutNoCull(TEX);
                    case Geo.GLOW -> RenderLayer.getEyes(TEX);
                    default -> ModRenderLayers.ENERGY_RIBBON;
                });
                if (layer == Geo.ADD) {
                    add(vc, pos, q.a, q.c0); add(vc, pos, q.b, q.c1); add(vc, pos, q.c, q.c2); add(vc, pos, q.d, q.c3);
                    continue;
                }
                V3 n = q.c.sub(q.a).cross(q.d.sub(q.b)).norm();
                int lt = layer == Geo.GLOW ? 0xF000F0 : light;
                V3[] ps = {q.a, q.b, q.c, q.d};
                int[] cs = {q.c0, q.c1, q.c2, q.c3};
                for (int i = 0; i < 4; i++) {
                    V3 p = ps[i];
                    int col = cs[i];
                    vc.vertex(pos, (float) p.x, (float) p.y, (float) p.z)
                            .color((col >> 16) & 255, (col >> 8) & 255, col & 255, (col >>> 24) & 255)
                            .texture(q.uv[i * 2] / TW, q.uv[i * 2 + 1] / TW)
                            .overlay(overlay).light(lt).normal(nrm, (float) n.x, (float) n.y, (float) n.z).next();
                }
            }
        }
    }

    public static void draw(MatrixStack m, VertexConsumerProvider vcp, int light, Consumer<Geo.Sink> build) {
        draw(m, vcp, light, OverlayTexture.DEFAULT_UV, build);
    }

    private static void add(VertexConsumer vc, Matrix4f pos, V3 p, int col) {
        float a = ((col >>> 24) & 255) / 255f;
        vc.vertex(pos, (float) p.x, (float) p.y, (float) p.z).color(((col >> 16) & 255) / 255f, ((col >> 8) & 255) / 255f, (col & 255) / 255f, a).next();
    }
}
