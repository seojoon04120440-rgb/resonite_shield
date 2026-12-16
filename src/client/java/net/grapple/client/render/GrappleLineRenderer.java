package net.grapple.client.render;

import net.grapple.client.GrappleClientState;
import net.grapple.entity.GrappleLineEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.orbitbands.client.render.Fx;
import org.joml.Matrix4f;

/**
 * 나노 섬유 줄.
 *  - 가운데 부드러운 띠 + 그 둘레를 꼬며 도는 가는 섬유 두 가닥 (꼬인 밧줄 느낌)
 *  - 날아갈 때는 손목에서 앵커까지 뻗고, 막 걸린 순간엔 팽팽하게 떨림(퉁), 놓으면 손목으로 되감김
 *  - 빗나가면 끝까지 뻗었다가 힘없이 처지며 사라짐
 *  - 앵커 자리에는 방사형 섬유가 블록 면에 달라붙은 자국
 *  - 결박: 대상 몸에 감긴 고리 여러 겹 + 대각선 섬유
 * 밝기는 그 자리 빛 밝기를 따른다 (밤엔 어둡게).
 */
public class GrappleLineRenderer extends EntityRenderer<GrappleLineEntity> {
    public GrappleLineRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(GrappleLineEntity e, float yaw, float td, MatrixStack m, VertexConsumerProvider vcp, int light) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.world == null) return;
        Entity oe = c.world.getEntityById(e.getOwnerId());
        if (!(oe instanceof PlayerEntity owner)) return;
        Vec3d origin = e.getLerpedPos(td);
        Vec3d camL = dispatcher.camera.getPos().subtract(origin);
        int kind = e.getKind();
        Vec3d anchor = e.getAnchor();
        LivingEntity target = null;
        if (kind == GrappleLineEntity.KIND_BIND || kind == GrappleLineEntity.KIND_YANK) {
            Entity t = c.world.getEntityById(e.getTargetId());
            if (t instanceof LivingEntity le) {
                target = le;
                anchor = le.getLerpedPos(td).add(0, le.getHeight() * 0.5, 0);
            }
        }
        float age = e.age + td;
        float prog = e.flyProgress(td);
        float ret = e.isRetracting() ? MathHelper.clamp((age - e.getRetractStart()) / GrappleLineEntity.RETRACT_TICKS, 0f, 1f) : 0f;
        float since = age - e.flyTicks();
        boolean attached = since >= 0 && !e.isRetracting() && kind != GrappleLineEntity.KIND_MISS;
        float[] base = e.getColor();
        float br = brightness(c.world, anchor.add(owner.getPos()).multiply(0.5));
        float[] rgb = {base[0] * br, base[1] * br, base[2] * br};
        VertexConsumer vc = vcp.getBuffer(FiberLayer.FIBER);
        Matrix4f mat = m.peek().getPositionMatrix();

        boolean sling = kind == GrappleLineEntity.KIND_SLING;
        Vec3d toA = anchor.subtract(owner.getPos());
        Vec3d perp = new Vec3d(-toA.z, 0, toA.x);
        perp = perp.lengthSquared() < 1.0E-6 ? Vec3d.ZERO : perp.normalize().multiply(0.6);
        int[] arms = e.getArm() == GrappleLineEntity.ARM_BOTH ? new int[]{GrappleLineEntity.ARM_RIGHT, GrappleLineEntity.ARM_LEFT} : new int[]{e.getArm()};
        for (int arm : arms) {
            Vec3d end = sling ? anchor.add(perp.multiply(arm == GrappleLineEntity.ARM_RIGHT ? -1 : 1)) : anchor;
            Vec3d hand = GrappleClientState.handPos(owner, arm, td, end);
            Vec3d tip = ret > 0 ? end.lerp(hand, ret) : hand.lerp(end, prog);
            float alpha = 0.95f;
            double sag = 0, twang = 0;
            if (kind == GrappleLineEntity.KIND_MISS && since > 0) {
                float k = since / Math.max(1f, 12f - e.flyTicks());
                sag = since * 0.22;
                alpha = 0.95f * MathHelper.clamp(1f - k, 0f, 1f);
            } else if (!attached && ret == 0) {
                sag = hand.distanceTo(end) * 0.03 * (1 - prog);
            } else if (ret > 0) {
                sag = 0.4 * ret;
            }
            if (attached && since < 8) twang = 0.14 * (1 - since / 8f);
            if (kind == GrappleLineEntity.KIND_BIND && attached) {
                alpha = 0.95f * MathHelper.clamp(1f - since / 6f, 0f, 1f);
            }
            if (alpha > 0.01f) fiber(vc, mat, hand.subtract(origin), tip.subtract(origin), camL, rgb, alpha, sag, twang, age);
            if (attached && (kind == GrappleLineEntity.KIND_SWING || sling || kind == GrappleLineEntity.KIND_ZIP)) {
                splat(vc, mat, end.subtract(origin), Vec3d.of(e.getSide().getVector()), camL, rgb, e.getId() * 31L + arm);
            }
        }
        if (kind == GrappleLineEntity.KIND_BIND && attached && target != null) wrap(vc, mat, target, td, origin, camL, rgb, since);
        super.render(e, yaw, td, m, vcp, light);
    }

    private static float brightness(World w, Vec3d at) {
        int packed = WorldRenderer.getLightmapCoordinates(w, BlockPos.ofFloored(at));
        int bl = LightmapTextureManager.getBlockLightCoordinates(packed);
        float sky = LightmapTextureManager.getSkyLightCoordinates(packed) * (1f - w.getAmbientDarkness() / 11f);
        return 0.32f + 0.68f * Math.max(bl, sky) / 15f;
    }

    /** 꼬인 섬유 줄 a→b. sag = 아래로 처짐, twang = 옆으로 떨림. */
    static void fiber(VertexConsumer vc, Matrix4f mat, Vec3d a, Vec3d b, Vec3d cam, float[] rgb, float alpha,
                      double sag, double twang, float phase) {
        Vec3d d = b.subtract(a);
        double len = d.length();
        if (len < 1.0E-3) return;
        int n = MathHelper.clamp((int) (len * 2.5), 4, 64);
        Vec3d[] bs = Fx.basis(d.normalize());
        float[] dark = {rgb[0] * 0.72f, rgb[1] * 0.74f, rgb[2] * 0.8f};
        Vec3d prev = null, prevH0 = null, prevH1 = null;
        for (int i = 0; i <= n; i++) {
            double t = (double) i / n;
            Vec3d p = a.add(d.multiply(t)).add(0, -sag * 4 * t * (1 - t), 0);
            if (twang > 0) p = p.add(bs[0].multiply(twang * Math.sin(Math.PI * t) * Math.sin(phase * 2.4 + t * 5)));
            double th = t * len * 9 + phase * 0.25;
            Vec3d h0 = p.add(bs[0].multiply(Math.cos(th) * 0.022)).add(bs[1].multiply(Math.sin(th) * 0.022));
            Vec3d h1 = p.add(bs[0].multiply(Math.cos(th + Math.PI) * 0.022)).add(bs[1].multiply(Math.sin(th + Math.PI) * 0.022));
            if (prev != null) {
                Fx.strip(vc, mat, prev, p, cam, 0.032, rgb, alpha * 0.85f, alpha * 0.85f);
                Fx.strip(vc, mat, prevH0, h0, cam, 0.008, dark, alpha, alpha);
                Fx.strip(vc, mat, prevH1, h1, cam, 0.008, dark, alpha, alpha);
            }
            prev = p;
            prevH0 = h0;
            prevH1 = h1;
        }
    }

    /** 앵커: 블록 면에 방사형으로 붙은 섬유 + 작은 고리 */
    private static void splat(VertexConsumer vc, Matrix4f mat, Vec3d c, Vec3d n, Vec3d cam, float[] rgb, long seed) {
        Vec3d at = c.add(n.multiply(0.02));
        Vec3d[] bs = Fx.basis(n);
        java.util.Random r = new java.util.Random(seed);
        for (int i = 0; i < 7; i++) {
            double ang = Math.PI * 2 * i / 7 + r.nextDouble() * 0.5;
            double len = 0.28 + r.nextDouble() * 0.28;
            Vec3d dir = bs[0].multiply(Math.cos(ang)).add(bs[1].multiply(Math.sin(ang)));
            Vec3d mid = at.add(dir.multiply(len * 0.55)).add(bs[0].multiply(Math.cos(ang + 1.6) * 0.04));
            Fx.strip(vc, mat, at, mid, cam, 0.018, rgb, 0.9f, 0.8f);
            Fx.strip(vc, mat, mid, at.add(dir.multiply(len)), cam, 0.014, rgb, 0.8f, 0.1f);
        }
        Fx.softRing(vc, mat, at, n, 0.15, 0.025, rgb, 0.85f, 16, 0);
        Fx.annulus(vc, mat, at, n, 0.07, 0.07, rgb, 0.9f, 0.6f, 10, 0);
    }

    /** 결박: 대상 몸에 감긴 섬유 */
    private static void wrap(VertexConsumer vc, Matrix4f mat, LivingEntity t, float td, Vec3d origin, Vec3d cam, float[] rgb, float since) {
        Vec3d base = t.getLerpedPos(td).subtract(origin);
        float h = t.getHeight(), w = t.getWidth();
        float grow = MathHelper.clamp(since / 4f, 0f, 1f);
        int rings = 4;
        for (int i = 0; i < rings; i++) {
            double y = h * (0.22 + 0.17 * i);
            Vec3d axis = new Vec3d(Math.sin(i * 1.3) * 0.22, 1, Math.cos(i * 1.7) * 0.22).normalize();
            double r = (w * 0.62 + 0.06) * (1.6 - 0.6 * grow);
            Fx.softRing(vc, mat, base.add(0, y, 0), axis, r, 0.028, rgb, 0.9f * grow, 22, i);
        }
        double r = w * 0.62 + 0.06;
        for (int k = 0; k < 4; k++) {
            double a0 = k * Math.PI / 2, a1 = a0 + Math.PI * 0.8;
            Vec3d p0 = base.add(Math.cos(a0) * r, h * 0.18, Math.sin(a0) * r);
            Vec3d p1 = base.add(Math.cos(a1) * r, h * 0.82, Math.sin(a1) * r);
            Fx.strip(vc, mat, p0, p1, cam, 0.02, rgb, 0.8f * grow, 0.8f * grow);
        }
    }

    @Override
    public boolean shouldRender(GrappleLineEntity entity, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public Identifier getTexture(GrappleLineEntity entity) {
        return CuffMesh.BASE;
    }
}
