package net.tempestmaul.client.anim;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.tempestmaul.TempestMaulMod;
import net.tempestmaul.item.TempestMaulItem;
import net.tempestmaul.network.MaulPackets;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * playerAnimator 3인칭 모션 (모션 파일 maul_*.json, 왼손잡이용 _l).
 * 레이어: 지속 자세(던지기 당기기·비행) 1300, 동작(던지기·받기·강타·벼락·슬램 등) 1400.
 * 방패·고리와 같은 규칙: 머리 금지, 지속 자세에 다리 금지, 웅크리면 모션 끄고 바닐라 자세.
 */
public final class MaulAnimations {
    private MaulAnimations() {}

    private static final Identifier LOOP_LAYER = TempestMaulMod.id("maul_loop_layer");
    private static final Identifier ACTION_LAYER = TempestMaulMod.id("maul_action_layer");
    private static final Map<Integer, String> CURRENT_LOOP = new HashMap<>();

    public static void init() {
        PlayerAnimationAccess.REGISTER_ANIMATION_EVENT.register((player, stack) -> {
            ModifierLayer<IAnimation> loop = new ModifierLayer<>();
            ModifierLayer<IAnimation> action = new ModifierLayer<>();
            stack.addAnimLayer(1300, loop);
            stack.addAnimLayer(1400, action);
            var data = PlayerAnimationAccess.getPlayerAssociatedData(player);
            data.set(LOOP_LAYER, loop);
            data.set(ACTION_LAYER, action);
        });
    }

    @SuppressWarnings("unchecked")
    @Nullable
    private static ModifierLayer<IAnimation> layer(AbstractClientPlayerEntity p, Identifier id) {
        IAnimation a = PlayerAnimationAccess.getPlayerAssociatedData(p).get(id);
        return a instanceof ModifierLayer<?> m ? (ModifierLayer<IAnimation>) m : null;
    }

    /** 망치를 든 팔이 몸의 왼팔이면 좌우 반전 모션을 쓴다. */
    private static boolean leftArm(AbstractClientPlayerEntity p) {
        Hand hand = TempestMaulItem.heldHand(p);
        Arm arm = hand == Hand.OFF_HAND ? p.getMainArm().getOpposite() : p.getMainArm();
        return arm == Arm.LEFT;
    }

    @Nullable
    private static KeyframeAnimationPlayer anim(String name, boolean left) {
        KeyframeAnimation a = PlayerAnimationRegistry.getAnimation(TempestMaulMod.id("maul_" + name + (left ? "_l" : "")));
        return a == null ? null : new KeyframeAnimationPlayer(a);
    }

    private static void fadeOut(ModifierLayer<IAnimation> layer, int ticks) {
        if (layer.getAnimation() != null) layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(ticks, Ease.INOUTSINE), null);
    }

    public static void updateLoop(AbstractClientPlayerEntity p) {
        ModifierLayer<IAnimation> loop = layer(p, LOOP_LAYER);
        if (loop == null) return;
        ItemStack s = TempestMaulItem.held(p);
        String want = null;
        if (!s.isEmpty() && !p.isInSneakingPose()) {
            if (TempestMaulItem.isFlying(s)) want = "fly";
            else if (p.isUsingItem() && TempestMaulItem.isMaul(p.getActiveItem())) want = "windup";
        }
        if (p.isInSneakingPose()) {
            ModifierLayer<IAnimation> action = layer(p, ACTION_LAYER);
            if (action != null && action.getAnimation() != null && action.getAnimation().isActive()) fadeOut(action, 2);
        }
        boolean left = leftArm(p);
        String key = want == null ? null : want + (left ? "_l" : "");
        String cur = CURRENT_LOOP.get(p.getId());
        if (key == null) {
            if (cur != null) {
                CURRENT_LOOP.remove(p.getId());
                fadeOut(loop, 4);
            }
            return;
        }
        if (!key.equals(cur) || loop.getAnimation() == null) {
            KeyframeAnimationPlayer a = anim(want, left);
            if (a != null) {
                loop.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(want.equals("fly") ? 6 : 3, Ease.OUTCUBIC), a);
                CURRENT_LOOP.put(p.getId(), key);
            }
        }
    }

    public static void playAction(AbstractClientPlayerEntity p, int animation) {
        String name = switch (animation) {
            case MaulPackets.ANIM_THROW -> "throw";
            case MaulPackets.ANIM_CATCH -> "catch";
            case MaulPackets.ANIM_SMASH -> "smash";
            case MaulPackets.ANIM_SUMMON -> "summon";
            case MaulPackets.ANIM_SLAM -> "slam";
            case MaulPackets.ANIM_SLAM_LAND -> "slam_land";
            case MaulPackets.ANIM_RECALL -> "recall";
            case MaulPackets.ANIM_UNWORTHY -> "unworthy";
            case MaulPackets.ANIM_FLY_START -> "fly_start";
            default -> null;
        };
        if (name == null) return;
        if (p.isInSneakingPose()) {
            p.swingHand(Hand.MAIN_HAND, false);
            return;
        }
        ModifierLayer<IAnimation> action = layer(p, ACTION_LAYER);
        if (action == null) return;
        KeyframeAnimationPlayer a = anim(name, leftArm(p));
        if (a == null) return;
        action.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(2, Ease.OUTQUAD), a);
    }
}
