package net.grapple.client.anim;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.grapple.GrappleMod;
import net.grapple.client.GrappleClientState;
import net.grapple.entity.GrappleLineEntity;
import net.grapple.network.GrappleNet;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * 그래플 3인칭 모션 (grapple_*.json).
 *  지속 자세: grapple_swing(_l) 스윙(반대팔로 균형) · grapple_sling 슬링샷 버팀 · grapple_zip 끌려가기
 *  동작: fire(_l), strand(_l), yank, release, sling_launch, combo, combo_perfect, finisher, kick, bound_hit
 * 줄을 잡은 팔은 TetherArmLayer 가 실시간으로 앵커를 향하게 덮어쓴다 (가장 높은 우선순위).
 * 웅크리면 모션을 끈다 (다른 무기와 같은 규칙, 단 팔 조준은 유지).
 */
public final class GrappleAnimations {
    private GrappleAnimations() {}

    private static final Identifier LOOP = GrappleMod.id("grapple_loop_layer");
    private static final Identifier ACTION = GrappleMod.id("grapple_action_layer");
    private static final Map<Integer, String> CUR = new HashMap<>();

    public static void init() {
        PlayerAnimationAccess.REGISTER_ANIMATION_EVENT.register((player, stack) -> {
            ModifierLayer<IAnimation> loop = new ModifierLayer<>(), action = new ModifierLayer<>();
            stack.addAnimLayer(1320, loop);
            stack.addAnimLayer(1420, action);
            stack.addAnimLayer(1520, new TetherArmLayer(player));
            var d = PlayerAnimationAccess.getPlayerAssociatedData(player);
            d.set(LOOP, loop);
            d.set(ACTION, action);
        });
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layer(AbstractClientPlayerEntity p, Identifier id) {
        IAnimation a = PlayerAnimationAccess.getPlayerAssociatedData(p).get(id);
        return a instanceof ModifierLayer<?> m ? (ModifierLayer<IAnimation>) m : null;
    }

    private static KeyframeAnimationPlayer anim(String name) {
        KeyframeAnimation a = PlayerAnimationRegistry.getAnimation(GrappleMod.id("grapple_" + name));
        return a == null ? null : new KeyframeAnimationPlayer(a);
    }

    public static void updateLoop(AbstractClientPlayerEntity p) {
        ModifierLayer<IAnimation> loop = layer(p, LOOP);
        if (loop == null) return;
        String want = null;
        GrappleLineEntity l = GrappleClientState.mainLine(p.getId());
        if (l != null && l.isAttached() && !p.isInSneakingPose()) {
            want = switch (l.getKind()) {
                case GrappleLineEntity.KIND_SWING -> l.getArm() == GrappleLineEntity.ARM_LEFT ? "swing_l" : "swing";
                case GrappleLineEntity.KIND_SLING -> "sling";
                case GrappleLineEntity.KIND_ZIP -> "zip";
                default -> null;
            };
        }
        String cur = CUR.get(p.getId());
        if (want == null) {
            if (cur != null) {
                CUR.remove(p.getId());
                if (loop.getAnimation() != null) loop.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(4, Ease.INOUTSINE), null);
            }
            return;
        }
        if (!want.equals(cur)) {
            KeyframeAnimationPlayer a = anim(want);
            if (a != null) {
                loop.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(4, Ease.OUTCUBIC), a);
                CUR.put(p.getId(), want);
            }
        }
    }

    public static void play(AbstractClientPlayerEntity p, int anim) {
        String name = switch (anim) {
            case GrappleNet.ANIM_FIRE_R -> "fire";
            case GrappleNet.ANIM_FIRE_L -> "fire_l";
            case GrappleNet.ANIM_STRAND_R -> "strand";
            case GrappleNet.ANIM_STRAND_L -> "strand_l";
            case GrappleNet.ANIM_YANK -> "yank";
            case GrappleNet.ANIM_RELEASE -> "release";
            case GrappleNet.ANIM_SLING_LAUNCH -> "sling_launch";
            case GrappleNet.ANIM_ZIP -> "fire";
            case GrappleNet.ANIM_COMBO -> "combo";
            case GrappleNet.ANIM_COMBO_PERFECT -> "combo_perfect";
            case GrappleNet.ANIM_FINISHER -> "finisher";
            case GrappleNet.ANIM_KICK -> "kick";
            case GrappleNet.ANIM_BOUND_HIT -> "bound_hit";
            case GrappleNet.ANIM_LOB -> "lob";
            case GrappleNet.ANIM_MODE -> "mode";
            default -> null;
        };
        if (name == null) return;
        if (p.isInSneakingPose()) {
            p.swingHand(Hand.MAIN_HAND, false);
            return;
        }
        ModifierLayer<IAnimation> action = layer(p, ACTION);
        KeyframeAnimationPlayer a = anim(name);
        if (action != null && a != null) action.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(2, Ease.OUTQUAD), a);
    }
}
