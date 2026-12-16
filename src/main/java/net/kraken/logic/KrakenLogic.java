package net.kraken.logic;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.kraken.KrakenConfig;
import net.kraken.item.KrakenRigItem;
import net.kraken.network.KrakenNet;
import net.kraken.registry.KrakenSounds;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.tempestmaul.logic.Lightning;
import net.tempestmaul.logic.MaulLogic;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * 서버: 전개/수납, 촉수 찌르기·내려찍기, 집게로 낚아채기(생물·아이템·블록 뽑기)·놓기·던지기, 4촉수 쓸어치기, 도약.
 * 촉수 모양(어디를 짚고 무엇을 쥐었는지)은 S2C 패킷으로 알려 모든 시청자가 같은 연출을 그린다.
 */
public final class KrakenLogic {
    private KrakenLogic() {}

    /** 촉수 번호: 0 오른쪽 위, 1 왼쪽 위, 2 오른쪽 아래, 3 왼쪽 아래 */
    private record Grab(Entity target, int tentacle, long start, boolean block) {}

    private record Thrown(Entity e, UUID owner, long at, boolean reinforced) {}

    private static final Map<UUID, Grab> GRABS = new HashMap<>();
    private static final Map<Integer, Thrown> THROWN = new HashMap<>();
    private static final Map<UUID, Integer> NEXT = new HashMap<>();
    private static final Map<UUID, Long> STRIKE_READY = new HashMap<>();

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(KrakenLogic::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> {
            release(h.player, false);
            NEXT.remove(h.player.getUuid());
            STRIKE_READY.remove(h.player.getUuid());
        });
    }

    private static int tier(PlayerEntity p) {
        return KrakenConfig.tier(KrakenRigItem.isReinforced(KrakenRigItem.held(p)));
    }

    public static void handle(ServerPlayerEntity p, int op) {
        ItemStack rig = KrakenRigItem.held(p);
        if (rig.isEmpty()) {
            org.slf4j.LoggerFactory.getLogger("hero_arsenal/kraken").info("[크라켄 리그] {} 의 리그를 찾지 못함 (op {})", p.getName().getString(), op);
            return;
        }
        if (!p.isAlive() || p.isSpectator()) return;
        if (op == KrakenNet.OP_DEPLOY) {
            toggle(p, rig);
            return;
        }
        if (!KrakenRigItem.isDeployed(rig)) return;
        switch (op) {
            case KrakenNet.OP_STRIKE -> strike(p);
            case KrakenNet.OP_GRAB -> { if (GRABS.containsKey(p.getUuid())) release(p, true); else grab(p); }
            case KrakenNet.OP_THROW -> { if (GRABS.containsKey(p.getUuid())) throwHeld(p); else grab(p); }
            case KrakenNet.OP_SWEEP -> sweep(p, rig);
            case KrakenNet.OP_LEAP -> leap(p);
            default -> { }
        }
    }

    // ───────────────────────── 전개 / 수납 ─────────────────────────

    private static void toggle(ServerPlayerEntity p, ItemStack rig) {
        boolean d = !KrakenRigItem.isDeployed(rig);
        KrakenRigItem.setDeployed(p, d);
        ServerWorld w = p.getServerWorld();
        boolean rf = KrakenRigItem.isReinforced(rig);
        w.playSound(null, p.getX(), p.getY() + 1, p.getZ(), d ? KrakenSounds.DEPLOY : KrakenSounds.RETRACT, SoundCategory.PLAYERS, 1f, rf ? 0.9f : 1f);
        if (d && rf) {
            w.playSound(null, p.getX(), p.getY() + 1, p.getZ(), KrakenSounds.SPARK, SoundCategory.PLAYERS, 0.8f, 1.1f);
            w.spawnParticles(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY() + 1.2, p.getZ(), 24, 0.6, 0.5, 0.6, 0.2);
        }
        if (!d) release(p, false);
        p.sendMessage(Text.translatable(d ? "message.kraken.deployed" : "message.kraken.retracted"), true);
        KrakenNet.broadcast(p, d ? KrakenNet.A_DEPLOY : KrakenNet.A_RETRACT, 0, -1, null);
    }

    // ───────────────────────── 찌르기 / 내려찍기 ─────────────────────────

    private static int nextTentacle(PlayerEntity p, boolean upperOnly) {
        int n = NEXT.getOrDefault(p.getUuid(), 0);
        NEXT.put(p.getUuid(), n + 1);
        Grab g = GRABS.get(p.getUuid());
        int t = upperOnly ? n % 2 : n % 4;
        if (g != null && g.tentacle == t) t = upperOnly ? 1 - t : (t + 1) % 4;
        return t;
    }

    private static EntityHitResult entityRay(PlayerEntity p, double range, java.util.function.Predicate<Entity> pred) {
        Vec3d eye = p.getEyePos(), look = p.getRotationVec(1f);
        BlockHitResult bh = p.getWorld().raycast(new RaycastContext(eye, eye.add(look.multiply(range)), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
        double lim = bh.getType() == HitResult.Type.BLOCK ? bh.getPos().distanceTo(eye) : range;
        Vec3d end = eye.add(look.multiply(lim));
        Box box = p.getBoundingBox().stretch(look.multiply(lim)).expand(1.5);
        EntityHitResult eh = ProjectileUtil.raycast(p, eye, end, box, e -> e != p && !e.isSpectator() && pred.test(e), lim * lim);
        if (eh == null) {
            eh = ProjectileUtil.raycast(p, eye, end, box, e -> e != p && !e.isSpectator() && pred.test(e)
                    && e.getBoundingBox().expand(0.7).raycast(eye, end).isPresent(), lim * lim);
        }
        return eh;
    }

    private static BlockHitResult blockRay(PlayerEntity p, double range) {
        Vec3d eye = p.getEyePos(), look = p.getRotationVec(1f);
        return p.getWorld().raycast(new RaycastContext(eye, eye.add(look.multiply(range)), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
    }

    private static void strike(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        long now = w.getTime();
        Long ready = STRIKE_READY.get(p.getUuid());
        if (ready != null && now < ready) return;
        STRIKE_READY.put(p.getUuid(), now + KrakenConfig.STRIKE_COOLDOWN);
        int t = tier(p);
        boolean rf = t == 1;
        double range = KrakenConfig.STRIKE_RANGE[t];
        Vec3d look = p.getRotationVec(1f);
        int tentacle = nextTentacle(p, false);
        EntityHitResult eh = entityRay(p, range, e -> e instanceof LivingEntity le && Lightning.canPush(le, p));
        Vec3d point;
        if (eh != null && eh.getEntity() instanceof LivingEntity le) {
            point = new Vec3d(le.getX(), le.getBodyY(0.55), le.getZ());
            if (Lightning.canHurt(le, p)) {
                le.timeUntilRegen = 0;
                le.damage(w.getDamageSources().playerAttack(p), KrakenConfig.STRIKE_DAMAGE[t]);
            }
            le.takeKnockback(KrakenConfig.STRIKE_KB[t], -look.x, -look.z);
            le.setVelocity(le.getVelocity().add(0, 0.28, 0));
            le.velocityModified = true;
            w.spawnParticles(ParticleTypes.CRIT, point.x, point.y, point.z, 10, 0.3, 0.3, 0.3, 0.3);
            if (rf) w.spawnParticles(ParticleTypes.ELECTRIC_SPARK, point.x, point.y, point.z, 12, 0.3, 0.3, 0.3, 0.25);
            w.playSound(null, point.x, point.y, point.z, KrakenSounds.IMPACT, SoundCategory.PLAYERS, 1.0f, 1.1f + w.random.nextFloat() * 0.2f);
        } else {
            BlockHitResult bh = blockRay(p, range);
            if (bh.getType() == HitResult.Type.BLOCK) {
                point = bh.getPos();
                slam(p, point, bh.getBlockPos(), t);
                KrakenNet.broadcast(p, KrakenNet.A_SLAM, tentacle, -1, point);
            } else {
                point = p.getEyePos().add(look.multiply(range));
            }
        }
        w.playSound(null, p.getX(), p.getY() + 1, p.getZ(), KrakenSounds.WHIP, SoundCategory.PLAYERS, 0.9f, 0.9f + w.random.nextFloat() * 0.25f);
        KrakenNet.broadcast(p, KrakenNet.A_STRIKE, tentacle, -1, point);
    }

    /** 촉수로 바닥·벽을 내려찍기: 주변 적 피해 + 약한 블록(유리·잎·풀) 파쇄 */
    private static void slam(ServerPlayerEntity p, Vec3d at, BlockPos hitPos, int t) {
        ServerWorld w = p.getServerWorld();
        BlockState hs = w.getBlockState(hitPos);
        if (!hs.isAir()) w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, hs), at.x, at.y, at.z, 24, 0.5, 0.2, 0.5, 0.15);
        w.spawnParticles(ParticleTypes.POOF, at.x, at.y, at.z, 6, 0.4, 0.1, 0.4, 0.04);
        w.playSound(null, at.x, at.y, at.z, KrakenSounds.SLAM, SoundCategory.PLAYERS, 1.1f, 0.9f + w.random.nextFloat() * 0.2f);
        float dmg = KrakenConfig.STRIKE_DAMAGE[t] * 0.6f;
        for (LivingEntity le : w.getEntitiesByClass(LivingEntity.class, new Box(at, at).expand(KrakenConfig.SLAM_RADIUS), le -> Lightning.canPush(le, p))) {
            if (Lightning.canHurt(le, p)) le.damage(w.getDamageSources().playerAttack(p), dmg);
            Vec3d d = le.getPos().subtract(at);
            d = d.lengthSquared() < 1.0E-4 ? new Vec3d(0, 0, 0) : new Vec3d(d.x, 0, d.z).normalize();
            le.setVelocity(le.getVelocity().add(d.x * 0.8, 0.45, d.z * 0.8));
            le.velocityModified = true;
        }
        if (!p.canModifyBlocks()) return;
        for (BlockPos bp : BlockPos.iterate(hitPos.add(-1, -1, -1), hitPos.add(1, 1, 1))) {
            BlockState s = w.getBlockState(bp);
            if (s.isAir() || s.hasBlockEntity()) continue;
            float hard = s.getHardness(w, bp);
            if (hard < 0 || hard > 0.3f) continue;
            if (!w.canPlayerModifyAt(p, bp)) continue;
            w.breakBlock(bp.toImmutable(), true, p);
        }
    }

    // ───────────────────────── 집게: 낚아채기 / 놓기 / 던지기 ─────────────────────────

    private static void grab(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        int t = tier(p);
        double range = KrakenConfig.GRAB_RANGE[t];
        int tentacle = nextTentacle(p, true);
        EntityHitResult eh = entityRay(p, range, e -> (e instanceof ItemEntity && e.isAlive())
                || (e instanceof FallingBlockEntity && e.isAlive())
                || (e instanceof LivingEntity le && Lightning.canPush(le, p)));
        Entity target = null;
        boolean block = false;
        if (eh != null) {
            target = eh.getEntity();
        } else {
            BlockHitResult bh = blockRay(p, range);
            if (bh.getType() == HitResult.Type.BLOCK) {
                BlockPos bp = bh.getBlockPos();
                BlockState s = w.getBlockState(bp);
                float hard = s.getHardness(w, bp);
                if (!s.isAir() && !s.hasBlockEntity() && hard >= 0 && hard <= KrakenConfig.GRAB_BLOCK_MAX_HARDNESS
                        && p.canModifyBlocks() && w.canPlayerModifyAt(p, bp) && s.getFluidState().isEmpty()) {
                    // 블록을 통째로 뜯어낸다
                    w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, s), bh.getPos().x, bh.getPos().y, bh.getPos().z, 30, 0.4, 0.4, 0.4, 0.15);
                    FallingBlockEntity fb = FallingBlockEntity.spawnFromBlock(w, bp, s);
                    fb.setNoGravity(true);
                    fb.timeFalling = 1;
                    fb.setHurtEntities(2f, 20);
                    target = fb;
                    block = true;
                    w.playSound(null, bp.getX(), bp.getY(), bp.getZ(), KrakenSounds.SLAM, SoundCategory.BLOCKS, 0.9f, 0.7f);
                }
            }
        }
        Vec3d point = target != null ? target.getPos() : p.getEyePos().add(p.getRotationVec(1f).multiply(range));
        if (target == null) {
            w.playSound(null, p.getX(), p.getY() + 1, p.getZ(), KrakenSounds.WHIP, SoundCategory.PLAYERS, 0.6f, 1.3f);
            KrakenNet.broadcast(p, KrakenNet.A_STRIKE, tentacle, -1, point);
            return;
        }
        GRABS.put(p.getUuid(), new Grab(target, tentacle, w.getTime(), block));
        if (target instanceof MobEntity mob) mob.getNavigation().stop();
        w.playSound(null, target.getX(), target.getY(), target.getZ(), KrakenSounds.GRAB, SoundCategory.PLAYERS, 1f, 1f);
        KrakenNet.broadcast(p, KrakenNet.A_GRAB, tentacle, target.getId(), point);
    }

    /** 쥔 것을 놓는다. 블록이면 다시 떨어져 제자리에 놓인다. */
    public static void release(ServerPlayerEntity p, boolean announce) {
        Grab g = GRABS.remove(p.getUuid());
        if (g == null) return;
        if (g.target instanceof FallingBlockEntity fb && fb.isAlive()) fb.setNoGravity(false);
        if (announce) {
            ServerWorld w = p.getServerWorld();
            w.playSound(null, g.target.getX(), g.target.getY(), g.target.getZ(), KrakenSounds.GRAB, SoundCategory.PLAYERS, 0.7f, 0.7f);
        }
        KrakenNet.broadcast(p, KrakenNet.A_RELEASE, g.tentacle, g.target.getId(), g.target.getPos());
    }

    private static void throwHeld(ServerPlayerEntity p) {
        Grab g = GRABS.remove(p.getUuid());
        if (g == null) return;
        ServerWorld w = p.getServerWorld();
        int t = tier(p);
        Vec3d look = p.getRotationVec(1f);
        Entity e = g.target;
        if (e instanceof FallingBlockEntity fb) fb.setNoGravity(false);
        Vec3d v = look.multiply(KrakenConfig.THROW_SPEED[t]).add(0, 0.25, 0);
        e.setVelocity(v);
        e.velocityModified = true;
        e.fallDistance = 0;
        THROWN.put(e.getId(), new Thrown(e, p.getUuid(), w.getTime(), t == 1));
        w.playSound(null, p.getX(), p.getY() + 1, p.getZ(), KrakenSounds.THROW, SoundCategory.PLAYERS, 1.1f, 0.9f);
        KrakenNet.broadcast(p, KrakenNet.A_THROW, g.tentacle, e.getId(), p.getEyePos().add(look.multiply(6)));
    }

    // ───────────────────────── 4촉수 쓸어치기 ─────────────────────────

    private static void sweep(ServerPlayerEntity p, ItemStack rig) {
        if (p.getItemCooldownManager().isCoolingDown(rig.getItem())) return;
        int t = tier(p);
        p.getItemCooldownManager().set(rig.getItem(), KrakenConfig.SWEEP_COOLDOWN[t]);
        ServerWorld w = p.getServerWorld();
        double r = KrakenConfig.SWEEP_RADIUS[t];
        Vec3d c = p.getPos().add(0, 1, 0);
        for (LivingEntity le : w.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(r, 2, r),
                le -> le.squaredDistanceTo(c) <= r * r && Lightning.canPush(le, p))) {
            if (Lightning.canHurt(le, p)) {
                le.timeUntilRegen = 0;
                le.damage(w.getDamageSources().playerAttack(p), KrakenConfig.SWEEP_DAMAGE[t]);
            }
            Vec3d d = new Vec3d(le.getX() - p.getX(), 0, le.getZ() - p.getZ());
            d = d.lengthSquared() < 1.0E-4 ? p.getRotationVec(1f) : d.normalize();
            double kb = KrakenConfig.SWEEP_KB[t];
            le.setVelocity(d.x * kb, 0.45, d.z * kb);
            le.velocityModified = true;
            if (t == 1) w.spawnParticles(ParticleTypes.ELECTRIC_SPARK, le.getX(), le.getBodyY(0.5), le.getZ(), 8, 0.3, 0.3, 0.3, 0.2);
        }
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2 * i / 12;
            w.spawnParticles(ParticleTypes.SWEEP_ATTACK, p.getX() + Math.cos(a) * r * 0.7, p.getY() + 1, p.getZ() + Math.sin(a) * r * 0.7, 1, 0, 0, 0, 0);
        }
        w.playSound(null, p.getX(), p.getY() + 1, p.getZ(), KrakenSounds.SWEEP, SoundCategory.PLAYERS, 1.2f, 0.95f);
        KrakenNet.broadcast(p, KrakenNet.A_SWEEP, 0, -1, c);
    }

    private static void leap(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        MaulLogic.grantSafeFall(p);
        BlockState below = w.getBlockState(p.getBlockPos().down());
        if (!below.isAir()) w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, below), p.getX(), p.getY(), p.getZ(), 30, 0.8, 0.1, 0.8, 0.2);
        w.spawnParticles(ParticleTypes.POOF, p.getX(), p.getY(), p.getZ(), 8, 0.6, 0.05, 0.6, 0.05);
        w.playSound(null, p.getX(), p.getY(), p.getZ(), KrakenSounds.LEAP, SoundCategory.PLAYERS, 1.1f, 0.9f);
        KrakenNet.broadcast(p, KrakenNet.A_LEAP, 0, -1, p.getPos());
    }

    // ───────────────────────── 매 틱 ─────────────────────────

    private static void tick(MinecraftServer server) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (KrakenRigItem.deployed(p)) {
                MaulLogic.grantSafeFall(p);
            } else if (GRABS.containsKey(p.getUuid())) {
                release(p, false);
            }
        }
        for (Iterator<Map.Entry<UUID, Grab>> it = GRABS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Grab> en = it.next();
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(en.getKey());
            Grab g = en.getValue();
            Entity e = g.target;
            if (p == null || !e.isAlive() || e.isRemoved() || e.getWorld() != p.getWorld() || e.squaredDistanceTo(p) > 24 * 24
                    || p.getWorld().getTime() - g.start > KrakenConfig.GRAB_MAX_TICKS) {
                it.remove();
                if (e instanceof FallingBlockEntity fb && fb.isAlive()) fb.setNoGravity(false);
                if (p != null) KrakenNet.broadcast(p, KrakenNet.A_RELEASE, g.tentacle, e.getId(), e.getPos());
                continue;
            }
            hold(p, g);
        }
        for (Iterator<Map.Entry<Integer, Thrown>> it = THROWN.entrySet().iterator(); it.hasNext(); ) {
            Thrown th = it.next().getValue();
            Entity e = th.e;
            if (!(e.getWorld() instanceof ServerWorld w)) {
                it.remove();
                continue;
            }
            long dt = w.getTime() - th.at;
            if (!e.isAlive() || dt > 60) {
                it.remove();
                continue;
            }
            if (dt < 2) continue;
            ServerPlayerEntity owner = server.getPlayerManager().getPlayer(th.owner);
            LivingEntity hitMob = null;
            if (owner != null) {
                for (LivingEntity le : w.getEntitiesByClass(LivingEntity.class, e.getBoundingBox().expand(0.4),
                        le -> le != e && Lightning.canHurt(le, owner))) {
                    hitMob = le;
                    break;
                }
            }
            if (hitMob != null || e.horizontalCollision || e.verticalCollision || e.isOnGround()) {
                impact(w, owner, e, th.reinforced);
                it.remove();
            }
        }
    }

    private static void hold(ServerPlayerEntity p, Grab g) {
        int t = tier(p);
        Entity e = g.target;
        Vec3d look = p.getRotationVec(1f);
        Vec3d holdAt = p.getEyePos().add(look.multiply(KrakenConfig.HOLD_DIST[t])).add(0, 0.7, 0).subtract(0, e.getHeight() * 0.5, 0);
        Vec3d d = holdAt.subtract(e.getPos());
        double len = d.length();
        Vec3d v = len < 1.0E-3 ? Vec3d.ZERO : d.multiply(Math.min(1.6, len * 0.45) / len);
        e.setVelocity(v);
        e.velocityModified = true;
        e.fallDistance = 0;
        if (e instanceof FallingBlockEntity fb) {
            fb.timeFalling = 1;
            fb.setNoGravity(true);
        }
        if (e instanceof MobEntity mob) {
            mob.getNavigation().stop();
            mob.setTarget(null);
        }
        if (e instanceof LivingEntity le && p.getWorld().getTime() % 20 == 0 && Lightning.canHurt(le, p)) {
            le.timeUntilRegen = 0;
            le.damage(p.getServerWorld().getDamageSources().playerAttack(p), KrakenConfig.SQUEEZE[t]);
        }
    }

    private static void impact(ServerWorld w, ServerPlayerEntity owner, Entity e, boolean reinforced) {
        Vec3d c = e.getPos().add(0, e.getHeight() * 0.5, 0);
        float dmg = KrakenConfig.IMPACT_DAMAGE[reinforced ? 1 : 0];
        if (owner != null) {
            for (LivingEntity le : w.getEntitiesByClass(LivingEntity.class, new Box(c, c).expand(KrakenConfig.IMPACT_RADIUS),
                    le -> Lightning.canPush(le, owner))) {
                if (Lightning.canHurt(le, owner)) {
                    le.timeUntilRegen = 0;
                    le.damage(w.getDamageSources().playerAttack(owner), le == e ? dmg * 0.8f : dmg);
                }
                Vec3d d = le.getPos().subtract(c);
                d = d.lengthSquared() < 1.0E-4 ? new Vec3d(0, 1, 0) : d.normalize();
                le.setVelocity(le.getVelocity().add(d.x * 0.6, 0.35, d.z * 0.6));
                le.velocityModified = true;
            }
        }
        w.spawnParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        w.spawnParticles(ParticleTypes.POOF, c.x, c.y, c.z, 12, 0.6, 0.4, 0.6, 0.06);
        BlockState below = w.getBlockState(BlockPos.ofFloored(c).down());
        if (!below.isAir()) w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, below), c.x, c.y - 0.4, c.z, 24, 0.6, 0.2, 0.6, 0.2);
        w.playSound(null, c.x, c.y, c.z, KrakenSounds.IMPACT, SoundCategory.PLAYERS, 1.3f, 0.75f);
        if (owner != null) KrakenNet.broadcast(owner, KrakenNet.A_IMPACT, 0, e.getId(), c);
    }
}
