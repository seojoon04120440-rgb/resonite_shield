package net.orbitbands.client.anim;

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
import net.orbitbands.OrbitBandsMod;
import net.orbitbands.client.render.FormationRenderer;
import net.orbitbands.item.OrbitBandsItem;
import net.orbitbands.network.ModPackets;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * playerAnimator 3인칭 모션.
 * 레이어 2개: 지속 자세(방어·충전·그래플) 1100, 동작(사출·채찍·일제 사격 등) 1200.
 *
 * 방패 모드에서 배운 규칙을 그대로 지킨다.
 *  - 머리는 건드리지 않는다, 다리는 지속 자세에서 쓰지 않는다
 *  - 웅크리면 모든 모션을 끄고 바닐라 자세 + 팔 휘두르기로 대신한다
 *    (playerAnimator 는 팔 각도만 지정해도 어깨 위치를 서 있는 자세로 덮어써서 웅크리면 어깨가 들린다)
 */
public final class BandsAnimations {
    private BandsAnimations() {}

    private static final Identifier LOOP_LAYER = OrbitBandsMod.id("bands_loop_layer");
    private static final Identifier ACTION_LAYER = OrbitBandsMod.id("bands_action_layer");
    private static final Map<Integer, String> CURRENT_LOOP = new HashMap<>();

    public static void init() {
        PlayerAnimationAccess.REGISTER_ANIMATION_EVENT.register((player, stack) -> {
            ModifierLayer<IAnimation> loop = new ModifierLayer<>();
            ModifierLayer<IAnimation> action = new ModifierLayer<>();
            stack.addAnimLayer(1100, loop);
            stack.addAnimLayer(1200, action);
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

    @Nullable
    private static KeyframeAnimationPlayer anim(String name) {
        KeyframeAnimation a = PlayerAnimationRegistry.getAnimation(OrbitBandsMod.id("orbit_" + name));
        return a == null ? null : new KeyframeAnimationPlayer(a);
    }

    private static void fadeOut(ModifierLayer<IAnimation> layer, int ticks) {
        if (layer.getAnimation() != null) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(ticks, Ease.INOUTSINE), null);
        }
    }

    /** 매 클라이언트 틱: 지금 맞는 지속 자세를 건다. */
    public static void updateLoop(AbstractClientPlayerEntity p, boolean grappling) {
        ModifierLayer<IAnimation> loop = layer(p, LOOP_LAYER);
        if (loop == null) return;
        ItemStack stack = OrbitBandsItem.held(p);
        String want = null;
        if (!stack.isEmpty() && !p.isInSneakingPose()) {
            if (grappling) want = "grapple";
            else if (FormationRenderer.isCharging(p, stack)) want = "charge";
            else if (OrbitBandsItem.isGuarding(p)) want = OrbitBandsItem.isAzure(stack) ? "dome" : "guard";
        }
        if (p.isInSneakingPose()) {
            ModifierLayer<IAnimation> action = layer(p, ACTION_LAYER);
            if (action != null && action.getAnimation() != null && action.getAnimation().isActive()) fadeOut(action, 2);
        }
        String cur = CURRENT_LOOP.get(p.getId());
        if (want == null) {
            if (cur != null) {
                CURRENT_LOOP.remove(p.getId());
                fadeOut(loop, 4);
            }
            return;
        }
        if (!want.equals(cur) || loop.getAnimation() == null) {
            KeyframeAnimationPlayer a = anim(want);
            if (a != null) {
                loop.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(4, Ease.OUTCUBIC), a);
                CURRENT_LOOP.put(p.getId(), want);
            }
        }
    }

    public static void playAction(AbstractClientPlayerEntity p, int animation) {
        String name = switch (animation) {
            case ModPackets.ANIM_FIRE_RIGHT -> "fire_r";
            case ModPackets.ANIM_FIRE_LEFT -> "fire_l";
            case ModPackets.ANIM_WHIP -> "whip";
            case ModPackets.ANIM_AIR_STEP -> "air_step";
            case ModPackets.ANIM_VOLLEY -> "volley";
            case ModPackets.ANIM_FORM -> "form";
            case ModPackets.ANIM_TINT -> "tint";
            case ModPackets.ANIM_LASH -> "lash";
            case ModPackets.ANIM_LASH_BACK -> "lash_back";
            case ModPackets.ANIM_LEAP -> "leap";
            case ModPackets.ANIM_SLAM -> "slam";
            case ModPackets.ANIM_SLAM_LAND -> "slam_land";
            case ModPackets.ANIM_PUNCH_RIGHT -> "punch_r";
            case ModPackets.ANIM_PUNCH_LEFT -> "punch_l";
            default -> null;
        };
        if (name == null) return;
        if (p.isInSneakingPose()) {
            boolean leftArm = animation == ModPackets.ANIM_FIRE_LEFT || animation == ModPackets.ANIM_PUNCH_LEFT;
            Hand hand = leftArm == (p.getMainArm() == Arm.LEFT) ? Hand.MAIN_HAND : Hand.OFF_HAND;
            p.swingHand(hand, false);
            return;
        }
        ModifierLayer<IAnimation> action = layer(p, ACTION_LAYER);
        if (action == null) return;
        KeyframeAnimationPlayer a = anim(name);
        if (a == null) return;
        action.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(2, Ease.OUTQUAD), a);
    }
}
