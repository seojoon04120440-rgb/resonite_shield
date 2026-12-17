package net.skyhawk.client.render;

import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.math.RotationAxis;
import net.skyhawk.client.SkyhawkFx;
import net.skyhawk.client.geo.BlasterGeo;

/**
 * 블래스터 한 정을 3D 로. 어느 손에 그려지는지(모드)로 그 손의 반동·총구 섬광을 정한다.
 * 3인칭은 지금 그리는 플레이어(CURRENT)를, 1인칭은 내 플레이어를 기준으로 한다.
 */
public class BlasterItemRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {
    /** PlayerEntityRenderer 가 그리는 동안 그 플레이어 (믹스인이 넣고 뺀다) */
    public static AbstractClientPlayerEntity CURRENT;
    /** 열 단계(0~10)별로 구워 둔 총 도형 */
    private static final GeoRender.Baked[] GUN = new GeoRender.Baked[11];

    @Override
    public void render(ItemStack stack, ModelTransformationMode mode, MatrixStack m, VertexConsumerProvider vcp, int light, int overlay) {
        MinecraftClient c = MinecraftClient.getInstance();
        AbstractClientPlayerEntity who = mode.isFirstPerson() ? c.player : (mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND
                || mode == ModelTransformationMode.THIRD_PERSON_RIGHT_HAND ? CURRENT : null);
        float recoil = 0, flash = 0, heat = 0;
        if (who != null) {
            boolean leftArm = mode == ModelTransformationMode.FIRST_PERSON_LEFT_HAND || mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND;
            Arm arm = leftArm ? Arm.LEFT : Arm.RIGHT;
            int hand = arm == who.getMainArm() ? 0 : 1;
            float td = c.getTickDelta();
            recoil = SkyhawkFx.recoil(who.getId(), hand, td);
            flash = SkyhawkFx.flash(who.getId(), hand, td);
            heat = SkyhawkFx.heat(who.getId());
        }
        float r = recoil;
        float fl = flash;
        float ht = heat;
        m.push();
        // 반동: 뒤로 밀리고 총구가 들림 (손잡이 근처를 축으로)
        if (r > 0) {
            m.translate(0, 0, (mode.isFirstPerson() ? 0.11 : 0.05) * r);
            m.translate(0.5, 0.36, 0.6);
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees((mode.isFirstPerson() ? 9 : 6) * r));
            m.translate(-0.5, -0.36, -0.6);
        }
        // 3인칭: 평소엔 총구가 앞을 보게 쥐고(모델 표시값 75도), 겨눌 때는 손목을 꺾어 팔과 나란히
        if (who != null && !mode.isFirstPerson() && net.skyhawk.client.anim.SkyhawkAnimations.aiming(who)) {
            float gx = (float) (BlasterGeo.GRIP.x / 16), gy = (float) (BlasterGeo.GRIP.y / 16), gz = (float) (BlasterGeo.GRIP.z / 16);
            m.translate(gx, gy, gz);
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-75f));
            m.translate(-gx, -gy, -gz);
        }
        m.scale(1 / 16f, 1 / 16f, 1 / 16f);
        int lv = Math.min(10, Math.round(ht * 10));
        if (GUN[lv] == null) {
            double h = lv / 10.0;
            GUN[lv] = GeoRender.bake(s -> BlasterGeo.gun(s, h));
        }
        GeoRender.draw(m, vcp, light, overlay, GUN[lv]);
        if (fl > 0.05f) GeoRender.draw(m, vcp, light, overlay, s -> BlasterGeo.flash(s, fl, fl * 7.3));
        m.pop();
    }
}
