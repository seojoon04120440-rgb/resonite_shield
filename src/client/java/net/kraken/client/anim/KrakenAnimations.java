package net.kraken.client.anim;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.kraken.KrakenMod;
import net.kraken.client.sim.RigSim;
import net.kraken.client.sim.RigSims;
import net.kraken.network.KrakenNet;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * 크라켄 리그 3인칭 모션 (kraken_*.json). 촉수가 주인공이라 몸은 지휘하듯 손짓한다.
 *  지속: hover(떠서 걷기: 팔을 살짝 벌려 균형), climb(벽 타기: 팔을 위로)
 *  동작: deploy, retract, strike(_l), grab, throw, sweep, leap
 */
public final class KrakenAnimations {
    private KrakenAnimations() {}

    private static final Identifier LOOP = KrakenMod.id("kraken_loop_layer");
    private static final Identifier ACTION = KrakenMod.id("kraken_action_layer");
    private static final Map<Integer, String> CUR = new HashMap<>();

    public static void init() {
        PlayerAnimationAccess.REGISTER_ANIMATION_EVENT.register((player, stack) -> {
            ModifierLayer<IAnimation> loop = new ModifierLayer<>(), action = new ModifierLayer<>();
            stack.addAnimLayer(1330, loop);
            stack.addAnimLayer(1430, action);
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
        KeyframeAnimation a = PlayerAnimationRegistry.getAnimation(KrakenMod.id("kraken_" + name));
        return a == null ? null : new KeyframeAnimationPlayer(a);
    }

    public static void updateLoop(AbstractClientPlayerEntity p) {
        ModifierLayer<IAnimation> loop = layer(p, LOOP);
        if (loop == null) return;
        RigSim s = RigSims.get(p.getId());
        String want = null;
        if (s != null && s.deployed && !p.isInSneakingPose()) {
            if (s.climbing) want = "climb";
            else if (s.hovering) want = "hover";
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
                loop.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(5, Ease.OUTCUBIC), a);
                CUR.put(p.getId(), want);
            }
        }
    }

    public static void play(AbstractClientPlayerEntity p, int action, int tentacle) {
        String name = switch (action) {
            case KrakenNet.A_DEPLOY -> "deploy";
            case KrakenNet.A_RETRACT -> "retract";
            case KrakenNet.A_STRIKE -> tentacle % 2 == 0 ? "strike" : "strike_l";
            case KrakenNet.A_GRAB -> "grab";
            case KrakenNet.A_THROW -> "throw";
            case KrakenNet.A_SWEEP -> "sweep";
            case KrakenNet.A_LEAP -> "leap";
            default -> null;
        };
        if (name == null) return;
        if (p.isInSneakingPose() && action != KrakenNet.A_THROW) {
            p.swingHand(Hand.MAIN_HAND, false);
            return;
        }
        ModifierLayer<IAnimation> layer = layer(p, ACTION);
        KeyframeAnimationPlayer a = anim(name);
        if (layer != null && a != null) layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(2, Ease.OUTQUAD), a);
    }
}
