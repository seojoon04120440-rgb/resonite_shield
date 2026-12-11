package net.resonite.shield.client.anim;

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
import net.resonite.shield.ResoniteShieldMod;
import net.resonite.shield.item.ResoniteShieldItem;
import net.resonite.shield.network.ModPackets;
import org.jetbrains.annotations.Nullable;

/**
 * playerAnimator 3인칭 전신 모션.
 * 모션은 오른팔 기준(resonite_*)과 좌우를 뒤집은 왼팔용(*_l), 그리고 웅크릴 때 쓰는 팔 전용판(*_c, *_c_l)이 있다.
 * (1.1.4: 웅크린 채 방어하면 몸통 모션이 바닐라 웅크리기 자세를 덮어써 머리와 몸이 떨어져 보였다)
 * 레이어 2개: 방어 1100, 동작 1200 → 동작이 방어 자세 위에 덮인다.
 * 모션 파일: assets/resonite_shield/player_animation/*.json (이름은 파일 안의 "name")
 */
public final class ShieldAnimations {
    private ShieldAnimations() {}

    private static final Identifier GUARD_LAYER = ResoniteShieldMod.id("guard_layer");
    private static final Identifier ACTION_LAYER = ResoniteShieldMod.id("action_layer");

    /** 방어 자세의 종류(팔 좌우 × 웅크림)를 기억해 두었다가 바뀌면 다시 건다. */
    private static final java.util.Map<Integer, Integer> GUARD_STATE = new java.util.HashMap<>();

    public static void init() {
        PlayerAnimationAccess.REGISTER_ANIMATION_EVENT.register((player, stack) -> {
            ModifierLayer<IAnimation> guard = new ModifierLayer<>();
            ModifierLayer<IAnimation> action = new ModifierLayer<>();
            stack.addAnimLayer(1100, guard);
            stack.addAnimLayer(1200, action);
            var data = PlayerAnimationAccess.getPlayerAssociatedData(player);
            data.set(GUARD_LAYER, guard);
            data.set(ACTION_LAYER, action);
        });
    }

    private static Identifier anim(String name, boolean leftArm, boolean crouch) {
        return ResoniteShieldMod.id("resonite_" + name + (crouch ? "_c" : "") + (leftArm ? "_l" : ""));
    }

    @SuppressWarnings("unchecked")
    @Nullable
    private static ModifierLayer<IAnimation> layer(AbstractClientPlayerEntity player, Identifier id) {
        IAnimation a = PlayerAnimationAccess.getPlayerAssociatedData(player).get(id);
        return a instanceof ModifierLayer<?> m ? (ModifierLayer<IAnimation>) m : null;
    }

    @Nullable
    private static KeyframeAnimationPlayer player(Identifier animId) {
        KeyframeAnimation anim = PlayerAnimationRegistry.getAnimation(animId);
        return anim == null ? null : new KeyframeAnimationPlayer(anim);
    }

    /** 매 클라이언트 틱, 보이는 모든 플레이어에 대해: 방어 중이면 방어 자세를 켜고, 아니면 끈다. */
    public static void updateGuard(AbstractClientPlayerEntity p) {
        ModifierLayer<IAnimation> guard = layer(p, GUARD_LAYER);
        if (guard == null) return;

        if (!ResoniteShieldItem.isGuarding(p)) {
            GUARD_STATE.remove(p.getId());
            fadeOut(guard, 4);
            return;
        }
        Arm arm = p.getActiveHand() == Hand.MAIN_HAND ? p.getMainArm() : p.getMainArm().getOpposite();
        boolean left = arm == Arm.LEFT;
        boolean crouch = p.isInSneakingPose();
        int state = (left ? 1 : 0) | (crouch ? 2 : 0);
        Integer current = GUARD_STATE.get(p.getId());
        if (guard.getAnimation() == null || current == null || current != state) {
            KeyframeAnimationPlayer pose = player(anim("guard", left, crouch));
            if (pose != null) {
                guard.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(3, Ease.OUTCUBIC), pose);
                GUARD_STATE.put(p.getId(), state);
            }
        }
    }

    private static void fadeOut(ModifierLayer<IAnimation> layer, int ticks) {
        if (layer.getAnimation() != null) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(ticks, Ease.INOUTSINE), null);
        }
    }

    /** 서버가 보낸 동작 모션 재생. */
    public static void playAction(AbstractClientPlayerEntity p, int animation, boolean leftArm) {
        String name = switch (animation) {
            case ModPackets.ANIM_THROW -> "throw";
            case ModPackets.ANIM_BASH -> "bash";
            case ModPackets.ANIM_CATCH -> "catch";
            case ModPackets.ANIM_PERFECT_CATCH -> "perfect_catch";
            case ModPackets.ANIM_RECALL -> "recall";
            default -> null;
        };
        if (name == null) return;
        ModifierLayer<IAnimation> action = layer(p, ACTION_LAYER);
        if (action == null) return;
        KeyframeAnimationPlayer anim = player(anim(name, leftArm, p.isInSneakingPose()));
        if (anim == null) return;
        action.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(2, Ease.OUTQUAD), anim);
    }
}
