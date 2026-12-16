package net.tremor.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.orbitbands.client.render.Fx;
import net.orbitbands.client.render.ModRenderLayers;
import net.tremor.TremorConfig;
import net.tremor.block.EmbeddedGauntletBlockEntity;
import org.joml.Matrix4f;

/**
 * 크레이터에 박힌 건틀릿.
 *  - 평소: 비스듬히 반쯤 묻혀 맥동하고, 방사기 쪽에서 잔번개가 튀며, 하늘로 희미한 에너지 기둥이 피어오른다 (멀리서도 보임)
 *  - 뽑기 0.8초: 떠오르며 점점 빨리 돌고 빛이 끓어오른다 → 터짐(진동 링은 TremorWaveEntity BURST)
 */
public class EmbeddedGauntletRenderer implements BlockEntityRenderer<EmbeddedGauntletBlockEntity> {
    public EmbeddedGauntletRenderer(BlockEntityRendererFactory.Context ctx) {
    }

    @Override
    public void render(EmbeddedGauntletBlockEntity be, float td, MatrixStack m, VertexConsumerProvider vcp, int light, int overlay) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world == null) return;
        float t = c.world.getTime() + td;
        long h = be.getPos().asLong() * 0x9E3779B97F4A7C15L;
        float yaw = (h >>> 40) % 360;
        long start = be.getExtractStart();
        float ex = start < 0 ? 0f : MathHelper.clamp((c.world.getTime() - start + td) / TremorConfig.EXTRACT_TICKS, 0f, 1f);
        float lift = ex * ex * 1.3f;
        float spin = ex * ex * 900f;
        float pulse = 0.55f + 0.35f * MathHelper.sin(t * 0.18f) + ex * 0.8f;

        m.push();
        m.translate(0.5, 0.25 + lift, 0.5);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw + spin));
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(150f * (1 - ex) + 180f * ex));   // 방사기가 땅에 비스듬히 박힘 → 뽑히며 방사기가 아래로 곧게 선다
        m.translate(0, -7.5 / 16.0, 0);
        GauntletMesh.render(m, vcp, LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, false, GauntletWorn.CYAN, pulse);
        m.pop();

        VertexConsumer vc = vcp.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        Matrix4f mat = m.peek().getPositionMatrix();
        Vec3d cam = c.gameRenderer.getCamera().getPos().subtract(Vec3d.of(be.getPos()));
        Vec3d core = new Vec3d(0.5, 0.45 + lift, 0.5);
        // 하늘로 피어오르는 기둥 (뽑히면 사라짐): 위로 갈수록 옅어지는 띠 몇 가닥이 천천히 일렁인다
        if (start < 0) {
            for (int k = 0; k < 3; k++) {
                double ph = t * 0.02 + k * 2.1;
                Vec3d a = core, prev = a;
                for (int s = 1; s <= 12; s++) {
                    double y = s * 3.5;
                    Vec3d p = new Vec3d(0.5 + Math.sin(ph + y * 0.11) * (0.25 + y * 0.015), 0.6 + y, 0.5 + Math.cos(ph * 1.3 + y * 0.09) * (0.25 + y * 0.015));
                    float fa = 0.32f * (1f - (s - 1) / 12f), fb = 0.32f * (1f - s / 12f);
                    Fx.strip(vc, mat, prev, p, cam, 0.18 + y * 0.01, k == 1 ? GauntletWorn.BLUE : GauntletWorn.CYAN, fa, fb);
                    prev = p;
                }
            }
        }
        // 잔번개
        long seed = (long) (t / 2) * 131 + be.getPos().asLong();
        java.util.Random r = new java.util.Random(seed);
        int n = start < 0 ? (r.nextFloat() < 0.5f ? 2 : 0) : 3 + (int) (ex * 6);
        for (int i = 0; i < n; i++) {
            Vec3d to = core.add((r.nextDouble() - 0.5) * (1.4 + ex * 2), r.nextDouble() * (0.6 + ex * 1.5), (r.nextDouble() - 0.5) * (1.4 + ex * 2));
            Fx.lightning(vc, mat, core, to, cam, 0.2, 0.025, Fx.WHITE_HOT, GauntletWorn.BLUE, 0.9f, seed + i, 4);
        }
        Fx.glowBall(vc, mat, core, cam, 0.5 + ex * 1.2, GauntletWorn.CYAN, 0.35f + ex * 0.5f);
        Fx.softRing(vc, mat, new Vec3d(0.5, 0.05, 0.5), new Vec3d(0, 1, 0), 0.9 + 0.15 * Math.sin(t * 0.2), 0.12, GauntletWorn.CYAN, 0.35f, 32, 0);
    }

    @Override
    public boolean rendersOutsideBoundingBox(EmbeddedGauntletBlockEntity be) {
        return true;
    }

    @Override
    public int getRenderDistance() {
        return 256;
    }
}
