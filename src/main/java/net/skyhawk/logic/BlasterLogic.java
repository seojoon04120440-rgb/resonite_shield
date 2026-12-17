package net.skyhawk.logic;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.skyhawk.SkyhawkConfig;
import net.skyhawk.network.SkyhawkNet;
import net.skyhawk.registry.SkyhawkSounds;
import net.tempestmaul.logic.Lightning;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 쌍연사: 우클릭을 누르는 동안 2틱마다 좌우 번갈아 한 발씩 (히트스캔, 사거리 42).
 * 연사 속도 때문에 맞은 대상의 무적 시간을 지우고, 넉백은 거의 없앤다 (밀려나며 빗나가지 않게).
 * 열: 한 발 +1, 쉬면 틱당 -2. 가득 차면 1.5초 과열 (탄약·내구도 대신 유일한 제약).
 */
public final class BlasterLogic {
    private BlasterLogic() {}

    private static final class Heat {
        int heat, lock, shot;
        long last;
    }

    private static final Map<UUID, Heat> HEAT = new HashMap<>();

    private static Heat heat(PlayerEntity p) {
        Heat h = HEAT.computeIfAbsent(p.getUuid(), k -> new Heat());
        long now = p.getWorld().getTime();
        long dt = now - h.last;
        if (dt > 0) {
            h.heat = Math.max(0, h.heat - (int) Math.min(1000, Math.max(0, dt - 1)) * SkyhawkConfig.HEAT_COOL);
            h.lock = (int) Math.max(0, h.lock - dt);
            h.last = now;
        }
        return h;
    }

    public static boolean overheated(PlayerEntity p) {
        return heat(p).lock > 0;
    }

    public static void fireTick(ServerPlayerEntity p, int used) {
        Heat h = heat(p);
        if (h.lock > 0) {
            p.stopUsingItem();
            return;
        }
        if (used % SkyhawkConfig.SHOT_INTERVAL != 0) return;
        int hand = (h.shot++) & 1; // 0 = 오른손, 1 = 왼손
        h.heat++;
        ServerWorld w = (ServerWorld) p.getWorld();
        Vec3d eye = p.getEyePos();
        Vec3d look = p.getRotationVec(1f);
        // 약간의 탄 퍼짐
        double sp = SkyhawkConfig.SHOT_SPREAD * (1 + h.heat / (double) SkyhawkConfig.HEAT_MAX);
        Vec3d dir = look.add(p.getRandom().nextGaussian() * sp, p.getRandom().nextGaussian() * sp, p.getRandom().nextGaussian() * sp).normalize();
        Vec3d end = eye.add(dir.multiply(SkyhawkConfig.SHOT_RANGE));
        BlockHitResult bh = w.raycast(new RaycastContext(eye, end, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
        Vec3d stop = bh.getType() == HitResult.Type.MISS ? end : bh.getPos();
        EntityHitResult eh = ProjectileUtil.raycast(p, eye, stop, new Box(eye, stop).expand(1.0),
                e -> e != p && e.canHit() && !e.isSpectator() && !(e instanceof PlayerEntity pl && pl.isCreative()), eye.squaredDistanceTo(stop));
        int kind = bh.getType() == HitResult.Type.MISS ? SkyhawkNet.HIT_NONE : SkyhawkNet.HIT_BLOCK;
        if (eh != null) {
            Entity t = eh.getEntity();
            stop = eh.getPos();
            kind = SkyhawkNet.HIT_ENTITY;
            if (t instanceof LivingEntity le && Lightning.canPush(le, p)) {
                Vec3d v = le.getVelocity();
                le.timeUntilRegen = 0;
                boolean head = stop.y > le.getEyeY() - 0.28;
                le.damage(p.getDamageSources().playerAttack(p), SkyhawkConfig.SHOT_DAMAGE * (head ? SkyhawkConfig.HEADSHOT : 1f));
                // 넉백 대신 맞을 때마다 살짝 밀림 (연사로 밀려나며 빗나가지 않을 정도)
                le.setVelocity(v.add(dir.multiply(0.06)).add(0, 0.01, 0));
                le.velocityModified = true;
            } else if (!(t instanceof LivingEntity)) {
                t.damage(p.getDamageSources().playerAttack(p), SkyhawkConfig.SHOT_DAMAGE);
            }
        }
        w.playSound(null, p.getX(), p.getEyeY() - 0.3, p.getZ(), SkyhawkSounds.SHOT, SoundCategory.PLAYERS, 0.55f,
                0.95f + p.getRandom().nextFloat() * 0.15f + (hand == 1 ? 0.05f : 0f));
        SkyhawkNet.tracer(p, hand, stop, kind, MathHelper.clamp(h.heat / (float) SkyhawkConfig.HEAT_MAX, 0f, 1f));
        if (h.heat >= SkyhawkConfig.HEAT_MAX) {
            h.lock = SkyhawkConfig.HEAT_LOCK;
            h.heat = SkyhawkConfig.HEAT_MAX / 2;
            w.playSound(null, p.getX(), p.getEyeY(), p.getZ(), SkyhawkSounds.OVERHEAT, SoundCategory.PLAYERS, 0.9f, 1.0f);
            SkyhawkNet.fx(p, SkyhawkNet.FX_OVERHEAT, p.getEyePos(), SkyhawkConfig.HEAT_LOCK);
            p.stopUsingItem();
        }
    }
}
