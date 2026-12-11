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
 * 모션은 오른팔 기준(resonite_*)과 좌우를 뒤집은 왼팔용(resonite_*_l) 두 벌이 있다.
 * 레이어 2개: 방어 1100, 동작 1200 → 동작이 방어 자세 위에 덮인다.
 * 모션 파일: assets/resonite_shield/player_animation/*.json (이름은 파일 안의 "name")
 */
public final class ShieldAnimations {
    private ShieldAnimations() {}

    private static final Identifier GUARD_LAYER = ResoniteShieldMod.id("guard_layer");
    private static final Identifier ACTION_LAYER = ResoniteShieldMod.id("action_layer");

    /** 방어 중인 팔을 기억해 두었다가 팔이 바뀌면 자세를 다시 건다. */
    private static final java.util.Map<Integer, Boolean> GUARD_ARM = new java.util.HashMap<>();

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

    private static Identifier anim(String name, boolean leftArm) {
        return ResoniteShieldMod.id(leftArm ? "resonite_" + name + "_l" : "resonite_" + name);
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
            GUARD_ARM.remove(p.getId());
            fadeOut(guard, 4);
            return;
        }
        Arm arm = p.getActiveHand() == Hand.MAIN_HAND ? p.getMainArm() : p.getMainArm().getOpposite();
        boolean left = arm == Arm.LEFT;
        Boolean current = GUARD_ARM.get(p.getId());
        if (guard.getAnimation() == null || current == null || current != left) {
            KeyframeAnimationPlayer pose = player(anim("guard", left));
            if (pose != null) {
                guard.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(3, Ease.OUTCUBIC), pose);
                GUARD_ARM.put(p.getId(), left);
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
        KeyframeAnimationPlayer anim = player(anim(name, leftArm));
        if (anim == null) return;
        action.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(2, Ease.OUTQUAD), anim);
    }
}
