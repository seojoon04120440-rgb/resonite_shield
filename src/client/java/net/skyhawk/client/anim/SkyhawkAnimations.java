package net.skyhawk.client.anim;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.Identifier;
import net.skyhawk.SkyhawkMod;
import net.skyhawk.client.WingPoses;
import net.skyhawk.client.geo.WingGeo;
import net.skyhawk.item.BlasterItem;

import java.util.HashMap;
import java.util.Map;

/**
 * 스카이호크 3인칭 모션 (skyhawk_*.json).
 *  지속(공중에서만, 다리 포함): glide(팔을 몸 옆 조종 손잡이로), boost(팔을 뒤로 바짝), dive(몸을 곧게 모음),
 *                              hover(팔 벌려 균형·다리 늘어뜨림), guard(두 팔로 날개를 앞으로 끌어 모음)
 *  블래스터를 쏘는 중이면 팔 없는 "_legs" 판을 써서 팔은 조준 자세(BipedAimMixin)에 맡긴다.
 *  동작: deploy(어깨를 젖히며 날개 전개), fold, hop(제트 도약), slam(착지 충격)
 */
public final class SkyhawkAnimations {
    private SkyhawkAnimations() {}

    private static final Identifier LOOP = SkyhawkMod.id("skyhawk_loop_layer");
    private static final Identifier ACTION = SkyhawkMod.id("skyhawk_action_layer");
    private static final Map<Integer, String> CUR = new HashMap<>();

    public static void init() {
        PlayerAnimationAccess.REGISTER_ANIMATION_EVENT.register((player, stack) -> {
            ModifierLayer<IAnimation> loop = new ModifierLayer<>(), action = new ModifierLayer<>();
            stack.addAnimLayer(1340, loop);
            stack.addAnimLayer(1440, action);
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
        KeyframeAnimation a = PlayerAnimationRegistry.getAnimation(SkyhawkMod.id("skyhawk_" + name));
        return a == null ? null : new KeyframeAnimationPlayer(a);
    }

    public static boolean aiming(AbstractClientPlayerEntity p) {
        return p.isUsingItem() && BlasterItem.isBlaster(p.getActiveItem());
    }

    public static void updateLoop(AbstractClientPlayerEntity p) {
        ModifierLayer<IAnimation> loop = layer(p, LOOP);
        if (loop == null) return;
        WingGeo.Pose q = WingPoses.pose(p, 1f);
        String want = null;
        if (q != null && q.open > 0.6 && !p.isOnGround() && !p.hasVehicle() && !p.isTouchingWater()) {
            double best = 0.35;
            if (q.glide > best) { best = q.glide; want = "glide"; }
            if (q.boost > best) { best = q.boost; want = "boost"; }
            if (q.dive > best) { best = q.dive; want = "dive"; }
            if (q.hover > best) { best = q.hover; want = "hover"; }
            if (q.guard > best) { want = "guard"; }
            if (want != null && aiming(p) && !"guard".equals(want)) want = want + "_legs";
        } else if (q != null && q.guard > 0.5 && q.open > 0.6 && !p.isInSneakingPose()) {
            want = "guard_ground";
        }
        String cur = CUR.get(p.getId());
        if (want == null) {
            if (cur != null) {
                CUR.remove(p.getId());
                if (loop.getAnimation() != null) loop.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(5, Ease.INOUTSINE), null);
            }
            return;
        }
        if (!want.equals(cur)) {
            KeyframeAnimationPlayer a = anim(want);
            if (a != null) {
                loop.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(6, Ease.INOUTSINE), a);
                CUR.put(p.getId(), want);
            }
        }
    }

    public static void play(AbstractClientPlayerEntity p, String name) {
        if (p.isInSneakingPose()) return;
        ModifierLayer<IAnimation> layer = layer(p, ACTION);
        KeyframeAnimationPlayer a = anim(name);
        if (layer != null && a != null) layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(2, Ease.OUTQUAD), a);
    }
}
