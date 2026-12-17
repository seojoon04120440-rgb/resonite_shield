package net.skyhawk.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.orbitbands.client.render.Fx;
import net.orbitbands.client.render.ModRenderLayers;
import net.skyhawk.client.geo.DroneGeo;
import net.skyhawk.entity.WingmanDroneEntity;

/** 윙맨 드론: 3D 몸체 + 돌아가는 덕트 팬, 대상이 있으면 센서 눈에서 대상까지 가는 붉은 조준선. */
public class DroneRenderer extends EntityRenderer<WingmanDroneEntity> {
    private static final float[] RED = {1f, 0.15f, 0.1f};
    private static GeoRender.Baked BODY;

    static GeoRender.Baked body() {
        if (BODY == null) BODY = GeoRender.bake(DroneGeo::body);
        return BODY;
    }

    public DroneRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        shadowRadius = 0.2f;
    }

    @Override
    public boolean shouldRender(WingmanDroneEntity e, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(WingmanDroneEntity e, float yaw, float td, MatrixStack m, VertexConsumerProvider vcp, int light) {
        float y = MathHelper.lerpAngleDegrees(td, e.prevYaw, e.getYaw());
        float pitch = MathHelper.lerp(td, e.prevPitch, e.getPitch());
        double t = e.age + td;
        double eye = 0.6 + 0.4 * Math.sin(t * 0.3);
        m.push();
        // 살짝 흔들리며 떠 있음 + 진행 방향으로 기울기
        m.translate(0, 0.12 + Math.sin(t * 0.21) * 0.03, 0);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-y));
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pitch * 0.6f));
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) Math.sin(t * 0.13) * 4f));
        m.scale(1 / 16f, 1 / 16f, 1 / 16f);
        GeoRender.draw(m, vcp, light, body());
        GeoRender.draw(m, vcp, light, s -> DroneGeo.moving(s, t * 1.1, eye));
        m.pop();
        // 조준선
        var w = MinecraftClient.getInstance().world;
        int tid = e.targetId();
        if (w != null && tid >= 0 && !e.isRecalling()) {
            Entity t2 = w.getEntityById(tid);
            if (t2 != null) {
                Vec3d base = e.getLerpedPos(td);
                Vec3d to = t2.getLerpedPos(td).add(0, t2.getHeight() * 0.6, 0).subtract(base);
                Vec3d from = new Vec3d(0, 0.15, 0);
                Vec3d cam = MinecraftClient.getInstance().gameRenderer.getCamera().getPos().subtract(base);
                float a = 0.25f + 0.1f * (float) Math.sin(t * 0.5);
                Fx.strip(vcp.getBuffer(ModRenderLayers.ENERGY_RIBBON), m.peek().getPositionMatrix(), from, to, cam, 0.02, RED, a, a * 0.4f);
            }
        }
        super.render(e, yaw, td, m, vcp, light);
    }

    @Override
    public Identifier getTexture(WingmanDroneEntity e) {
        return GeoRender.TEX;
    }
}
