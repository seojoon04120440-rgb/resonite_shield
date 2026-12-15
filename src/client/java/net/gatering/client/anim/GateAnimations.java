package net.gatering.client.anim;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.gatering.GateRingMod;
import net.gatering.network.GateNet;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;

/**
 * 관문 반지 3인칭 모션 (gate_*.json). 반지를 낀 왼손은 앞으로 내밀어 기준을 잡고, 오른손으로 원을 그린다.
 * 웅크리면 모션 대신 바닐라 팔 휘두르기 (다른 무기와 같은 규칙).
 */
public final class GateAnimations {
    private GateAnimations() {}

    private static final Identifier LAYER = GateRingMod.id("gate_action_layer");

    public static void init() {
        PlayerAnimationAccess.REGISTER_ANIMATION_EVENT.register((player, stack) -> {
            ModifierLayer<IAnimation> layer = new ModifierLayer<>();
            stack.addAnimLayer(1450, layer);
            PlayerAnimationAccess.getPlayerAssociatedData(player).set(LAYER, layer);
        });
    }

    @SuppressWarnings("unchecked")
    public static void play(AbstractClientPlayerEntity p, int anim) {
        String name = switch (anim) {
            case GateNet.ANIM_DRAW -> "draw";
            case GateNet.ANIM_CUT -> "cut";
            case GateNet.ANIM_SHUTTER -> "shutter";
            case GateNet.ANIM_STEP -> "step";
            case GateNet.ANIM_GATE -> "gate";
            case GateNet.ANIM_CLOSE -> "close";
            default -> null;
        };
        if (name == null) return;
        if (p.isInSneakingPose()) {
            p.swingHand(Hand.MAIN_HAND, false);
            return;
        }
        IAnimation a = PlayerAnimationAccess.getPlayerAssociatedData(p).get(LAYER);
        if (!(a instanceof ModifierLayer<?> ml)) return;
        KeyframeAnimation k = PlayerAnimationRegistry.getAnimation(GateRingMod.id("gate_" + name));
        if (k == null) return;
        ((ModifierLayer<IAnimation>) ml).replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(2, Ease.OUTQUAD), new KeyframeAnimationPlayer(k));
    }
}
