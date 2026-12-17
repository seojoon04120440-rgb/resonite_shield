package net.speedster.client.anim;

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
import net.speedster.SpeedsterMod;
import net.speedster.client.SpeedsterClientState;
import net.speedster.logic.BlitzState;
import net.speedster.registry.SpeedsterItems;

import java.util.HashMap;
import java.util.Map;

/**
 * 스피드스터 3인칭 모션 (speedster_*.json).
 *  지속: inject(주사 놓는 중), carry(사람·몹을 안고 달림), run(블리츠로 달릴 때 몸을 앞으로 숙임)
 *  동작: goggles(켤 때 고글을 눌러 씀), deflect(투사체 튕기기), catch(낚아채기)
 */
public final class SpeedsterAnimations {
    private SpeedsterAnimations() {}

    private static final Identifier LOOP = SpeedsterMod.id("speedster_loop_layer");
    private static final Identifier ACTION = SpeedsterMod.id("speedster_action_layer");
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
        KeyframeAnimation a = PlayerAnimationRegistry.getAnimation(SpeedsterMod.id("speedster_" + name));
        return a == null ? null : new KeyframeAnimationPlayer(a);
    }

    public static void updateLoop(AbstractClientPlayerEntity p) {
        ModifierLayer<IAnimation> loop = layer(p, LOOP);
        if (loop == null) return;
        String want = null;
        if (p.isUsingItem() && p.getActiveItem().isOf(SpeedsterItems.SPEEDSTER_SERUM)) want = "inject";
        else if (SpeedsterClientState.CARRYING.containsKey(p.getId())) want = "carry";
        else if (BlitzState.CLIENT_ACTIVE.contains(p.getId()) && !p.isInSneakingPose() && Math.hypot(p.getVelocity().x, p.getVelocity().z) > 0.25) want = "run";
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

    public static void play(AbstractClientPlayerEntity p, String name) {
        if (p.isInSneakingPose()) return;
        ModifierLayer<IAnimation> action = layer(p, ACTION);
        KeyframeAnimationPlayer a = anim(name);
        if (action != null && a != null) action.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(2, Ease.OUTQUAD), a);
    }
}
