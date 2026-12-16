package net.tremor.client.anim;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.tremor.TremorMod;
import net.tremor.item.TremorGauntletItem;
import net.tremor.network.TremorNet;

import java.util.HashMap;
import java.util.Map;

/**
 * 건틀릿 3인칭 모션 (tremor_*.json, 왼팔에 끼면 _l). 차징 중은 지속 자세(tremor_charge), 나머지는 동작.
 * 웅크리면 모션을 끈다 (다른 무기와 같은 규칙).
 */
public final class TremorAnimations {
    private TremorAnimations() {}

    private static final Identifier LOOP = TremorMod.id("tremor_loop_layer");
    private static final Identifier ACTION = TremorMod.id("tremor_action_layer");
    private static final Map<Integer, String> CUR = new HashMap<>();

    public static void init() {
        PlayerAnimationAccess.REGISTER_ANIMATION_EVENT.register((player, stack) -> {
            ModifierLayer<IAnimation> loop = new ModifierLayer<>(), action = new ModifierLayer<>();
            stack.addAnimLayer(1310, loop);
            stack.addAnimLayer(1410, action);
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

    private static boolean left(AbstractClientPlayerEntity p) {
        Hand h = TremorGauntletItem.isGauntlet(p.getMainHandStack()) ? Hand.MAIN_HAND : Hand.OFF_HAND;
        return (h == Hand.MAIN_HAND ? p.getMainArm() : p.getMainArm().getOpposite()) == Arm.LEFT;
    }

    private static KeyframeAnimationPlayer anim(String name, boolean left) {
        KeyframeAnimation a = PlayerAnimationRegistry.getAnimation(TremorMod.id("tremor_" + name + (left ? "_l" : "")));
        return a == null ? null : new KeyframeAnimationPlayer(a);
    }

    public static void updateLoop(AbstractClientPlayerEntity p) {
        ModifierLayer<IAnimation> loop = layer(p, LOOP);
        if (loop == null) return;
        boolean charging = !p.isInSneakingPose() && p.isUsingItem() && TremorGauntletItem.isGauntlet(p.getActiveItem())
                && p.getItemUseTime() > 4;
        String want = charging ? "charge" + (left(p) ? "_l" : "") : null;
        String cur = CUR.get(p.getId());
        if (want == null) {
            if (cur != null) {
                CUR.remove(p.getId());
                if (loop.getAnimation() != null) loop.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(3, Ease.INOUTSINE), null);
            }
            return;
        }
        if (!want.equals(cur)) {
            KeyframeAnimationPlayer a = anim("charge", left(p));
            if (a != null) {
                loop.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(4, Ease.OUTCUBIC), a);
                CUR.put(p.getId(), want);
            }
        }
    }

    public static void play(AbstractClientPlayerEntity p, int anim) {
        String name = switch (anim) {
            case TremorNet.ANIM_BLAST -> "blast";
            case TremorNet.ANIM_MEGA -> "mega";
            case TremorNet.ANIM_RECOIL -> "recoil";
            case TremorNet.ANIM_SLAM -> "slam";
            case TremorNet.ANIM_SLAM_LAND -> "slam_land";
            case TremorNet.ANIM_PUNCH -> "punch";
            default -> null;
        };
        if (name == null) return;
        if (p.isInSneakingPose()) {
            p.swingHand(Hand.MAIN_HAND, false);
            return;
        }
        ModifierLayer<IAnimation> action = layer(p, ACTION);
        KeyframeAnimationPlayer a = anim(name, left(p));
        if (action != null && a != null) action.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(2, Ease.OUTQUAD), a);
    }
}
