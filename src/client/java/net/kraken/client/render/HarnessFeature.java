package net.kraken.client.render;

import net.kraken.item.KrakenRigItem;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;

/** 등에 메는 하네스 (척추 판 + 촉수 소켓 4개). 리그를 들고 있으면 보인다. */
public class HarnessFeature extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    public HarnessFeature(FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> ctx) {
        super(ctx);
    }

    @Override
    public void render(MatrixStack m, VertexConsumerProvider vcp, int light, AbstractClientPlayerEntity p,
                       float limbAngle, float limbDistance, float td, float age, float headYaw, float headPitch) {
        ItemStack rig = KrakenRigItem.held(p);
        if (rig.isEmpty() || p.isInvisible()) return;
        m.push();
        getContextModel().body.rotate(m);
        TentacleMesh.harness(m, vcp, light, KrakenRigItem.isReinforced(rig));
        m.pop();
    }
}
