package net.grapple.client.render;

import net.grapple.client.GrappleClientState;
import net.grapple.client.combat.CombatFxClient;
import net.grapple.combat.CombatWebMode;
import net.grapple.entity.CombatWebProjectileEntity;
import net.grapple.entity.GrappleLineEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.orbitbands.client.render.Fx;
import net.orbitbands.client.render.ModRenderLayers;
import org.joml.Matrix4f;

/**
 * 전투 웹 탄환.
 *  날아갈 때: 하얀 거미줄 뭉치 + 뒤로 꼬이며 흩날리는 섬유 꼬리 (모드 색이 살짝 섞임)
 *  테이저: 뭉치 둘레로 푸른 아크가 튄다 / 그레네이드: 큰 뭉치를 감싼 회전하는 그물 고리
 *  얭크로 이어졌을 때: 손목 노즐에서 대상까지 꼬인 줄
 */
public class CombatWebProjectileRenderer extends EntityRenderer<CombatWebProjectileEntity> {
    public CombatWebProjectileRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(CombatWebProjectileEntity e, float yaw, float td, MatrixStack m, VertexConsumerProvider vcp, int light) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world == null) return;
        Vec3d origin = e.getLerpedPos(td);
        Vec3d cam = dispatcher.camera.getPos().subtract(origin);
        CombatWebMode mode = e.getMode();
        float[] tint = mode.color();
        float[] col = {(CombatFxClient.WEB[0] * 2 + tint[0]) / 3, (CombatFxClient.WEB[1] * 2 + tint[1]) / 3, (CombatFxClient.WEB[2] * 2 + tint[2]) / 3};
        Matrix4f mat = m.peek().getPositionMatrix();
        float age = e.age + td;

        if (e.getLinkedId() >= 0) {
            Entity t = c.world.getEntityById(e.getLinkedId());
            if (e.getOwner() instanceof PlayerEntity owner && t != null) {
                Vec3d end = t.getLerpedPos(td).add(0, t.getHeight() * 0.5, 0);
                Vec3d hand = GrappleClientState.handPos(owner, GrappleLineEntity.ARM_RIGHT, td, end);
                VertexConsumer vc = vcp.getBuffer(FiberLayer.FIBER);
                GrappleLineRenderer.fiber(vc, mat, hand.subtract(origin), end.subtract(origin), cam, col, 0.95f, 0, 0.05, age);
            }
            return;
        }

        Vec3d v = e.getVelocity();
        Vec3d dir = v.lengthSquared() < 1.0E-6 ? new Vec3d(0, 0, 1) : v.normalize();
        boolean grenade = mode == CombatWebMode.WEB_GRENADE;
        double size = grenade ? 0.3 : 0.15;
        VertexConsumer vc = vcp.getBuffer(FiberLayer.FIBER);
        // 뭉치
        Fx.glowBall(vc, mat, Vec3d.ZERO, cam, size, col, 0.95f);
        Fx.glowBall(vc, mat, Vec3d.ZERO, cam, size * 0.6, CombatFxClient.WEB, 1f);
        // 꼬리: 세 가닥이 꼬이며 뒤로
        double tail = grenade ? 0.9 : Math.min(2.4, 0.6 + v.length() * 0.55);
        Vec3d[] b = Fx.basis(dir);
        int seg = 10;
        for (int k = 0; k < 3; k++) {
            Vec3d prev = null;
            for (int s = 0; s <= seg; s++) {
                double t = (double) s / seg;
                double th = k * Math.PI * 2 / 3 + t * 6 + age * 0.8;
                double rad = size * 0.6 * (1 - t * 0.4) + t * 0.06;
                Vec3d p = dir.multiply(-tail * t).add(b[0].multiply(Math.cos(th) * rad)).add(b[1].multiply(Math.sin(th) * rad));
                if (prev != null) Fx.strip(vc, mat, prev, p, cam, 0.018, col, 0.9f * (float) (1 - t + 0.1), 0.9f * (float) (1 - t));
                prev = p;
            }
        }
        if (grenade) {
            for (int i = 0; i < 3; i++) {
                Vec3d axis = new Vec3d(Math.sin(age * 0.3 + i * 2.1), Math.cos(age * 0.25 + i), Math.sin(age * 0.2 + i * 1.3)).normalize();
                Fx.softRing(vc, mat, Vec3d.ZERO, axis, size * 1.15, 0.025, col, 0.85f, 20, 0);
            }
        }
        if (mode == CombatWebMode.TASER_WEB) {
            VertexConsumer glow = vcp.getBuffer(ModRenderLayers.ENERGY_RIBBON);
            long seed = (long) (age / 1.5f) * 977 + e.getId();
            java.util.Random r = new java.util.Random(seed);
            for (int i = 0; i < 3; i++) {
                Vec3d to = new Vec3d(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().multiply(0.35 + r.nextDouble() * 0.25);
                Fx.lightning(glow, mat, Vec3d.ZERO, to, cam, 0.1, 0.018, Fx.WHITE_HOT, CombatFxClient.BLUE, 0.95f, seed + i, 3);
            }
            Fx.glowBall(glow, mat, Vec3d.ZERO, cam, 0.35, CombatFxClient.BLUE, 0.5f);
        }
    }

    @Override
    public boolean shouldRender(CombatWebProjectileEntity entity, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public Identifier getTexture(CombatWebProjectileEntity entity) {
        return CuffMesh.BASE;
    }
}
