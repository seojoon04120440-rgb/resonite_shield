package net.grapple.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.grapple.client.GrappleClientState;
import net.grapple.client.SwingController;
import net.grapple.entity.GrappleLineEntity;
import net.grapple.item.GrappleCuffsItem;
import net.grapple.logic.GrappleAim;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import net.orbitbands.client.render.Fx;
import net.orbitbands.client.render.ModRenderLayers;
import org.joml.Matrix4f;

/** 우클릭하면 줄이 걸릴 블록 면에 회전하는 작은 조준 고리 (슬링샷이면 금색 두 점 + 방향 화살표). */
public final class AnchorPreview {
    private AnchorPreview() {}

    private static final float[] WHITE = {0.85f, 0.92f, 1f};
    private static final float[] CYAN = {0.45f, 0.85f, 1f};
    private static final float[] GOLD = {1f, 0.7f, 0.2f};

    public static void render(WorldRenderContext ctx) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.player == null || c.world == null || ctx.matrixStack() == null || c.currentScreen != null) return;
        if (!GrappleCuffsItem.isCuffs(c.player.getMainHandStack())) return;
        GrappleLineEntity line = GrappleClientState.mainLine(c.player.getId());
        if (line != null && line.isAttached()) return;
        GrappleAim.Anchor a = SwingController.preview;
        if (a == null) return;
        Vec3d cam = ctx.camera().getPos();
        float t = c.world.getTime() + ctx.tickDelta();
        Vec3d n = Vec3d.of(a.side().getVector());
        Vec3d at = a.pos().add(n.multiply(0.03));
        boolean sling = a.kind() == GrappleAim.KIND_SLING;
        float[] col = sling ? GOLD : a.assisted() ? CYAN : WHITE;
        MatrixStack m = ctx.matrixStack();
        VertexConsumerProvider.Immediate imm = c.getBufferBuilders().getEntityVertexConsumers();
        m.push();
        m.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        Matrix4f mat = m.peek().getPositionMatrix();
        VertexConsumer vc = imm.getBuffer(ModRenderLayers.ENERGY_RIBBON);
        Vec3d camRel = cam.subtract(at);
        double dist = Math.sqrt(camRel.lengthSquared());
        double R = 0.22 + dist * 0.012;
        Vec3d[] b = Fx.basis(n);
        int dashes = 8;
        double spin = t * 0.12;
        for (int i = 0; i < dashes; i++) {
            double a0 = spin + Math.PI * 2 * i / dashes, a1 = a0 + Math.PI * 2 / dashes * 0.5;
            Vec3d p0 = b[0].multiply(Math.cos(a0) * R).add(b[1].multiply(Math.sin(a0) * R));
            Vec3d p1 = b[0].multiply(Math.cos(a1) * R).add(b[1].multiply(Math.sin(a1) * R));
            Fx.strip(vc, mat, p0, p1, camRel, 0.02 + dist * 0.001, col, 0.75f, 0.75f);
        }
        Fx.glowBall(vc, mat, Vec3d.ZERO, camRel, 0.06 + dist * 0.004, col, 0.8f);
        if (sling) {
            Vec3d toMe = new Vec3d(c.player.getX() - at.x, 0, c.player.getZ() - at.z);
            if (toMe.lengthSquared() > 1.0E-4) {
                Vec3d fwd = toMe.normalize().multiply(-1);
                Vec3d side = new Vec3d(-fwd.z, 0, fwd.x).multiply(0.6);
                Fx.glowBall(vc, mat, side, camRel.subtract(side), 0.1, GOLD, 0.8f);
                Fx.glowBall(vc, mat, side.multiply(-1), camRel.add(side), 0.1, GOLD, 0.8f);
                double pulse = (t * 0.06) % 1.0;
                Vec3d tip = fwd.multiply(0.5 + pulse * 0.6);
                Fx.strip(vc, mat, tip.subtract(fwd.multiply(0.35)).add(side.multiply(0.3)), tip, camRel, 0.03, GOLD, 0.2f, 0.8f);
                Fx.strip(vc, mat, tip.subtract(fwd.multiply(0.35)).subtract(side.multiply(0.3)), tip, camRel, 0.03, GOLD, 0.2f, 0.8f);
            }
        }
        m.pop();
        imm.draw(ModRenderLayers.ENERGY_RIBBON);
    }
}
