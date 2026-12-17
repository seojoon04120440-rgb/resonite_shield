package net.skyhawk.client.sound;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.MathHelper;
import net.skyhawk.client.WingPoses;
import net.skyhawk.client.geo.WingGeo;
import net.skyhawk.registry.SkyhawkSounds;

import java.util.HashMap;
import java.util.Map;

/**
 * 반복 소리: 날개 편 플레이어마다 제트 엔진음(분사 세기 따라 크기·음높이)과 바람 소리(속도 따라).
 */
public final class FlightSounds {
    private FlightSounds() {}

    private static final Map<Integer, Loop[]> LOOPS = new HashMap<>();

    private static final class Loop extends MovingSoundInstance {
        final AbstractClientPlayerEntity p;
        final boolean jet;

        Loop(AbstractClientPlayerEntity p, SoundEvent ev, boolean jet) {
            super(ev, SoundCategory.PLAYERS, p.getRandom());
            this.p = p;
            this.jet = jet;
            repeat = true;
            repeatDelay = 0;
            volume = 0.01f;
            x = p.getX();
            y = p.getY() + 1;
            z = p.getZ();
        }

        @Override
        public void tick() {
            if (p.isRemoved() || p.getWorld() != MinecraftClient.getInstance().world) {
                setDone();
                return;
            }
            WingGeo.Pose q = WingPoses.pose(p, 1f);
            if (q == null || q.open < 0.5) {
                setDone();
                return;
            }
            x = p.getX();
            y = p.getY() + 1;
            z = p.getZ();
            if (jet) {
                volume = (float) MathHelper.clamp(q.thrust * 0.9, 0.0, 1.0);
                pitch = (float) (0.75 + q.thrust * 0.5);
            } else {
                double s = p.isOnGround() ? 0 : q.speed;
                volume = (float) MathHelper.clamp((s - 0.15) * 1.2, 0, 1);
                pitch = (float) (0.8 + s * 0.6);
            }
        }

        boolean finished() {
            return isDone();
        }
    }

    public static void tick(MinecraftClient c) {
        if (c.world == null) {
            LOOPS.clear();
            return;
        }
        for (AbstractClientPlayerEntity p : c.world.getPlayers()) {
            if (WingPoses.open(p) < 0.5) continue;
            Loop[] l = LOOPS.get(p.getId());
            if (l == null || l[0].finished() || l[1].finished()) {
                l = new Loop[]{new Loop(p, SkyhawkSounds.JET_LOOP, true), new Loop(p, SkyhawkSounds.WIND_LOOP, false)};
                LOOPS.put(p.getId(), l);
                c.getSoundManager().play(l[0]);
                c.getSoundManager().play(l[1]);
            }
        }
        LOOPS.entrySet().removeIf(e -> e.getValue()[0].finished() && e.getValue()[1].finished());
    }
}
