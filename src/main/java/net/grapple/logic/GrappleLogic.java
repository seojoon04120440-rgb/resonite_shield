package net.grapple.logic;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.grapple.GrappleConfig;
import net.grapple.api.GrappleModules;
import net.grapple.api.GrappleStats;
import net.grapple.entity.GrappleLineEntity;
import net.grapple.item.GrappleCuffsItem;
import net.grapple.network.GrappleNet;
import net.grapple.registry.GrappleSounds;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.tempestmaul.logic.Lightning;
import net.tempestmaul.logic.MaulLogic;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * 서버 쪽: 줄 만들기·놓기, 결박·당기기·피니셔, 스윙 킥, 파쿠르 콤보 확인, 낙하 피해 면제.
 * 몸의 움직임(스윙·슬링샷·지퍼·콤보 부스트)은 줄 주인의 클라이언트가 계산한다.
 */
public final class GrappleLogic {
    private GrappleLogic() {}

    private static final DustParticleEffect FIBER = new DustParticleEffect(new Vector3f(0.95f, 0.97f, 1f), 0.8f);

    /** 플레이어 → 지금 몸을 끄는 줄 */
    private static final Map<UUID, GrappleLineEntity> MAIN = new HashMap<>();
    /** 다음 스윙에 쓸 팔 (좌우 번갈아) */
    private static final Map<UUID, Integer> NEXT_ARM = new HashMap<>();
    private static final Map<UUID, Long> STRAND_CD = new HashMap<>();
    private static final Map<UUID, Long> COMBO_LAST = new HashMap<>();

    private record Bound(LivingEntity target, UUID owner, long until) {}

    private record Yanked(LivingEntity target, UUID owner, long at) {}

    private static final Map<UUID, Bound> BOUND = new HashMap<>();
    private static final Map<UUID, Yanked> YANKED = new HashMap<>();
    /** 스윙 킥: 서버가 아는 이전 위치(속도 계산) · 대상별 쿨다운 */
    private static final Map<UUID, Vec3d> LAST_POS = new HashMap<>();
    private static final Map<Integer, Long> KICK_CD = new HashMap<>();

    public static void init() {
        AttackEntityCallback.EVENT.register(GrappleLogic::onAttack);
        ServerTickEvents.END_SERVER_TICK.register(GrappleLogic::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> {
            UUID id = h.player.getUuid();
            GrappleLineEntity l = MAIN.remove(id);
            if (l != null) l.discard();
            NEXT_ARM.remove(id);
            STRAND_CD.remove(id);
            COMBO_LAST.remove(id);
            LAST_POS.remove(id);
        });
    }

    public static void handle(ServerPlayerEntity p, int op, int arg) {
        if (!p.isAlive() || p.isSpectator()) return;
        boolean holding = !GrappleCuffsItem.held(p).isEmpty();
        switch (op) {
            case GrappleNet.OP_FIRE -> { if (holding) fire(p); }
            case GrappleNet.OP_RELEASE -> {
                GrappleLineEntity l = MAIN.get(p.getUuid());
                if (l != null && !l.isRemoved()) release(p, l, true);
            }
            case GrappleNet.OP_STRAND -> { if (holding) strand(p); }
            case GrappleNet.OP_COMBO -> { if (holding) combo(p, arg & 0xFF, (arg & 0x100) != 0); }
            case GrappleNet.OP_MODE_CYCLE -> net.grapple.combat.CombatWebLogic.cycle(p);
            case GrappleNet.OP_COMBAT_FIRE -> net.grapple.combat.CombatWebLogic.fire(p);
            default -> { }
        }
    }

    // ───────────────────────── 우클릭: 스윙 / 슬링샷 ─────────────────────────

    private static int nextArm(PlayerEntity p) {
        int a = NEXT_ARM.getOrDefault(p.getUuid(), 0);
        NEXT_ARM.put(p.getUuid(), 1 - a);
        return a;
    }

    private static void fire(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        GrappleLineEntity old = MAIN.remove(p.getUuid());
        if (old != null && !old.isRemoved()) old.retract();
        GrappleStats s = GrappleModules.stats(p);
        GrappleAim.Anchor a = GrappleAim.find(p, s);
        if (a == null) {
            miss(p, s.range * 0.4, s);
            return;
        }
        boolean sling = a.kind() == GrappleAim.KIND_SLING;
        int arm = sling ? GrappleLineEntity.ARM_BOTH : nextArm(p);
        GrappleLineEntity line = GrappleLineEntity.create(p, sling ? GrappleLineEntity.KIND_SLING : GrappleLineEntity.KIND_SWING,
                arm, a.pos(), a.side(), a.block(), null, s.lineColor);
        w.spawnEntity(line);
        MAIN.put(p.getUuid(), line);
        w.playSound(null, p.getX(), p.getEyeY(), p.getZ(), GrappleSounds.FIRE, SoundCategory.PLAYERS, 0.9f, 0.95f + w.random.nextFloat() * 0.15f);
        GrappleNet.broadcastAnimation(p, sling ? GrappleNet.ANIM_SLING_CHARGE : arm == 1 ? GrappleNet.ANIM_FIRE_L : GrappleNet.ANIM_FIRE_R);
    }

    private static void miss(ServerPlayerEntity p, double dist, GrappleStats s) {
        ServerWorld w = p.getServerWorld();
        int arm = nextArm(p);
        Vec3d end = p.getEyePos().add(p.getRotationVec(1f).multiply(dist));
        GrappleLineEntity line = GrappleLineEntity.create(p, GrappleLineEntity.KIND_MISS, arm, end, null, null, null, s.lineColor);
        w.spawnEntity(line);
        w.playSound(null, p.getX(), p.getEyeY(), p.getZ(), GrappleSounds.MISS, SoundCategory.PLAYERS, 0.7f, 1.1f);
        GrappleNet.broadcastAnimation(p, arm == 1 ? GrappleNet.ANIM_FIRE_L : GrappleNet.ANIM_FIRE_R);
    }

    /** 줄 끝이 블록에 닿은 순간 (엔티티 tick 에서) */
    public static void onLineAttached(ServerPlayerEntity p, GrappleLineEntity line) {
        ServerWorld w = p.getServerWorld();
        Vec3d a = line.getAnchor();
        net.minecraft.util.math.BlockPos bp = net.minecraft.util.math.BlockPos.ofFloored(a.subtract(Vec3d.of(line.getSide().getVector()).multiply(0.05)));
        w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, w.getBlockState(bp)), a.x, a.y, a.z, 8, 0.15, 0.15, 0.15, 0.1);
        w.spawnParticles(FIBER, a.x, a.y, a.z, 6, 0.2, 0.2, 0.2, 0.02);
        w.playSound(null, a.x, a.y, a.z, GrappleSounds.ATTACH, SoundCategory.PLAYERS, 0.8f, 1.0f + w.random.nextFloat() * 0.2f);
        if (line.getKind() == GrappleLineEntity.KIND_ZIP) {
            w.playSound(null, p.getX(), p.getY(), p.getZ(), GrappleSounds.ZIP, SoundCategory.PLAYERS, 0.9f, 1.0f);
        }
        MaulLogic.grantSafeFall(p);
        GrappleModules.forEachActive(p, m -> m.onAttach(p, a, line.getKind()));
    }

    /** 놓기. byPlayer = 플레이어가 버튼을 뗐다 (아니면 서버가 끊음). */
    public static void release(ServerPlayerEntity p, GrappleLineEntity line, boolean byPlayer) {
        if (MAIN.get(p.getUuid()) == line) MAIN.remove(p.getUuid());
        boolean wasAttached = line.isAttached();
        line.retract();
        MaulLogic.grantSafeFall(p);
        if (!wasAttached) return;
        ServerWorld w = p.getServerWorld();
        int kind = line.getKind();
        if (kind == GrappleLineEntity.KIND_SLING) {
            w.playSound(null, p.getX(), p.getY(), p.getZ(), GrappleSounds.SLING_LAUNCH, SoundCategory.PLAYERS, 1.0f, 1.0f);
            w.spawnParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.1, p.getZ(), 10, 0.4, 0.05, 0.4, 0.06);
            GrappleNet.broadcastAnimation(p, GrappleNet.ANIM_SLING_LAUNCH);
        } else if (kind == GrappleLineEntity.KIND_ZIP) {
            GrappleNet.broadcastAnimation(p, GrappleNet.ANIM_RELEASE);
        } else if (byPlayer) {
            w.playSound(null, p.getX(), p.getY(), p.getZ(), GrappleSounds.RELEASE, SoundCategory.PLAYERS, 0.8f, 1.0f + w.random.nextFloat() * 0.2f);
            GrappleNet.broadcastAnimation(p, GrappleNet.ANIM_RELEASE);
        }
        GrappleModules.forEachActive(p, m -> m.onRelease(p, kind));
    }

    // ───────────────────────── 좌클릭 줄: 결박 / 당기기 / 지퍼 ─────────────────────────

    private static void strand(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        long now = w.getTime();
        Long cd = STRAND_CD.get(p.getUuid());
        if (cd != null && now < cd) return;
        STRAND_CD.put(p.getUuid(), now + GrappleConfig.STRAND_COOLDOWN);
        GrappleStats s = GrappleModules.stats(p);
        GrappleAim.Strand st = GrappleAim.strand(p, s, e -> e instanceof LivingEntity le && Lightning.canPush(le, p));
        int arm = nextArm(p);
        if (st.entity() != null) {
            LivingEntity t = st.entity();
            boolean yank = isBoundBy(t, p);
            GrappleLineEntity line = GrappleLineEntity.create(p, yank ? GrappleLineEntity.KIND_YANK : GrappleLineEntity.KIND_BIND, arm,
                    new Vec3d(t.getX(), t.getBodyY(0.5), t.getZ()), null, null, t, s.lineColor);
            w.spawnEntity(line);
            w.playSound(null, p.getX(), p.getEyeY(), p.getZ(), GrappleSounds.FIRE, SoundCategory.PLAYERS, 0.8f, 1.25f);
            GrappleNet.broadcastAnimation(p, yank ? GrappleNet.ANIM_YANK : arm == 1 ? GrappleNet.ANIM_STRAND_L : GrappleNet.ANIM_STRAND_R);
            return;
        }
        if (st.block() != null) {
            GrappleLineEntity old = MAIN.remove(p.getUuid());
            if (old != null && !old.isRemoved()) old.retract();
            GrappleLineEntity line = GrappleLineEntity.create(p, GrappleLineEntity.KIND_ZIP, arm, st.block().getPos(), st.block().getSide(),
                    st.block().getBlockPos(), null, s.lineColor);
            w.spawnEntity(line);
            MAIN.put(p.getUuid(), line);
            w.playSound(null, p.getX(), p.getEyeY(), p.getZ(), GrappleSounds.FIRE, SoundCategory.PLAYERS, 0.9f, 1.15f);
            GrappleNet.broadcastAnimation(p, GrappleNet.ANIM_ZIP);
            return;
        }
        miss(p, s.strandRange * 0.6, s);
    }

    public static boolean isBoundBy(LivingEntity t, PlayerEntity owner) {
        Bound b = BOUND.get(t.getUuid());
        return b != null && b.owner.equals(owner.getUuid()) && b.target.getWorld().getTime() < b.until;
    }

    public static boolean isBound(LivingEntity t) {
        Bound b = BOUND.get(t.getUuid());
        return b != null && b.target.getWorld().getTime() < b.until;
    }

    public static void applyBind(ServerPlayerEntity p, LivingEntity t, GrappleLineEntity line) {
        ServerWorld w = p.getServerWorld();
        GrappleStats s = GrappleModules.stats(p);
        BOUND.put(t.getUuid(), new Bound(t, p.getUuid(), w.getTime() + s.bindTicks));
        t.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, s.bindTicks, 5, false, false), p);
        t.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, s.bindTicks, 1, false, false), p);
        if (t instanceof MobEntity mob) mob.getNavigation().stop();
        if (Lightning.canHurt(t, p)) t.damage(w.getDamageSources().playerAttack(p), GrappleConfig.BIND_DAMAGE + s.punchBonus * 0.5f);
        w.playSound(null, t.getX(), t.getY(), t.getZ(), GrappleSounds.BIND, SoundCategory.PLAYERS, 1.0f, 1.0f);
        w.spawnParticles(FIBER, t.getX(), t.getBodyY(0.5), t.getZ(), 14, t.getWidth() * 0.5, t.getHeight() * 0.4, t.getWidth() * 0.5, 0.02);
        GrappleModules.forEachActive(p, m -> m.onBind(p, t));
    }

    public static void applyYank(ServerPlayerEntity p, LivingEntity t) {
        ServerWorld w = p.getServerWorld();
        BOUND.remove(t.getUuid());
        t.removeStatusEffect(StatusEffects.SLOWNESS);
        Vec3d to = p.getPos().add(p.getRotationVec(1f).multiply(1.4)).add(0, 0.6, 0);
        Vec3d d = to.subtract(t.getPos());
        double dist = d.length();
        double speed = Math.min(GrappleConfig.YANK_SPEED, 0.35 + dist * 0.13) * GrappleModules.stats(p).zipSpeed / GrappleConfig.ZIP_SPEED;
        Vec3d v = dist < 1.0E-3 ? Vec3d.ZERO : d.multiply(1 / dist).multiply(speed).add(0, 0.32, 0);
        t.setVelocity(v);
        t.velocityModified = true;
        t.fallDistance = 0;
        YANKED.put(t.getUuid(), new Yanked(t, p.getUuid(), w.getTime()));
        w.playSound(null, t.getX(), t.getY(), t.getZ(), GrappleSounds.YANK, SoundCategory.PLAYERS, 1.0f, 1.0f);
        w.spawnParticles(ParticleTypes.CLOUD, t.getX(), t.getY() + 0.2, t.getZ(), 6, 0.3, 0.1, 0.3, 0.04);
    }

    // ───────────────────────── 파쿠르 콤보 ─────────────────────────

    private static void combo(ServerPlayerEntity p, int combo, boolean perfect) {
        ServerWorld w = p.getServerWorld();
        GrappleStats s = GrappleModules.stats(p);
        long now = w.getTime();
        Long last = COMBO_LAST.get(p.getUuid());
        if (last != null && now - last < 4) return;           // 너무 잦은 신호는 무시
        COMBO_LAST.put(p.getUuid(), now);
        int c = MathHelper.clamp(combo, 1, s.maxCombo);
        MaulLogic.grantSafeFall(p);
        w.playSound(null, p.getX(), p.getY(), p.getZ(), GrappleSounds.COMBO, SoundCategory.PLAYERS, 0.7f + c * 0.08f, 0.9f + c * 0.12f + (perfect ? 0.15f : 0f));
        w.spawnParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.05, p.getZ(), 4 + c * 2, 0.3, 0.02, 0.3, 0.03);
        if (perfect) w.spawnParticles(FIBER, p.getX(), p.getY() + 0.8, p.getZ(), 10, 0.4, 0.5, 0.4, 0.05);
        GrappleNet.broadcastAnimation(p, perfect ? GrappleNet.ANIM_COMBO_PERFECT : GrappleNet.ANIM_COMBO);
        GrappleModules.forEachActive(p, m -> m.onCombo(p, c, perfect));
    }

    // ───────────────────────── 근접: 결박 연계 / 피니셔 ─────────────────────────

    private static ActionResult onAttack(PlayerEntity player, World world, Hand hand, Entity target, EntityHitResult hit) {
        if (world.isClient || !(player instanceof ServerPlayerEntity sp) || !(target instanceof LivingEntity le)) return ActionResult.PASS;
        if (!GrappleCuffsItem.isCuffs(player.getMainHandStack())) return ActionResult.PASS;
        MinecraftServer server = sp.getServer();
        if (server == null) return ActionResult.PASS;
        ServerWorld w = sp.getServerWorld();
        GrappleStats s = GrappleModules.stats(sp);
        Yanked y = YANKED.get(le.getUuid());
        boolean finisher = y != null && y.owner.equals(sp.getUuid()) && w.getTime() - y.at <= GrappleConfig.FINISHER_WINDOW;
        boolean bound = isBoundBy(le, sp);
        if (!finisher && !bound) return ActionResult.PASS;
        // 바닐라 타격이 먼저 들어가고 그 다음 틱에 추가 피해
        server.execute(() -> {
            if (!le.isAlive()) return;
            le.timeUntilRegen = 0;
            if (finisher) {
                YANKED.remove(le.getUuid());
                le.damage(w.getDamageSources().playerAttack(sp), GrappleConfig.FINISHER_BONUS + s.punchBonus);
                Vec3d look = sp.getRotationVec(1f);
                le.setVelocity(look.x * 1.6, 0.65, look.z * 1.6);
                le.velocityModified = true;
                w.playSound(null, le.getX(), le.getY(), le.getZ(), GrappleSounds.FINISHER, SoundCategory.PLAYERS, 1.2f, 1.0f);
                w.spawnParticles(ParticleTypes.EXPLOSION, le.getX(), le.getBodyY(0.5), le.getZ(), 1, 0, 0, 0, 0);
                w.spawnParticles(FIBER, le.getX(), le.getBodyY(0.5), le.getZ(), 24, 0.6, 0.6, 0.6, 0.15);
                GrappleNet.broadcastAnimation(sp, GrappleNet.ANIM_FINISHER);
                GrappleModules.forEachActive(sp, m -> m.onFinisher(sp, le));
            } else {
                le.damage(w.getDamageSources().playerAttack(sp), GrappleConfig.BOUND_PUNCH_BONUS + s.punchBonus);
                Bound b = BOUND.get(le.getUuid());
                if (b != null) BOUND.put(le.getUuid(), new Bound(le, b.owner, Math.max(b.until, w.getTime() + GrappleConfig.BOUND_REFRESH)));
                w.playSound(null, le.getX(), le.getY(), le.getZ(), GrappleSounds.KICK, SoundCategory.PLAYERS, 0.9f, 1.3f);
                w.spawnParticles(ParticleTypes.CRIT, le.getX(), le.getBodyY(0.6), le.getZ(), 8, 0.3, 0.3, 0.3, 0.2);
                GrappleNet.broadcastAnimation(sp, GrappleNet.ANIM_BOUND_HIT);
            }
        });
        return ActionResult.PASS;
    }

    // ───────────────────────── 매 틱 ─────────────────────────

    private static void tick(MinecraftServer server) {
        // 결박 유지
        for (Iterator<Map.Entry<UUID, Bound>> it = BOUND.entrySet().iterator(); it.hasNext(); ) {
            Bound b = it.next().getValue();
            LivingEntity t = b.target;
            if (!t.isAlive() || t.isRemoved() || t.getWorld().getTime() >= b.until) {
                it.remove();
                continue;
            }
            Vec3d v = t.getVelocity();
            t.setVelocity(v.x * 0.15, Math.min(v.y, 0.0), v.z * 0.15);
            if (t instanceof PlayerEntity) t.velocityModified = true;
            if (t instanceof MobEntity mob) {
                mob.getNavigation().stop();
                mob.setJumping(false);
            }
            if (t.age % 6 == 0 && t.getWorld() instanceof ServerWorld sw) {
                sw.spawnParticles(FIBER, t.getX(), t.getBodyY(0.5), t.getZ(), 2, t.getWidth() * 0.4, t.getHeight() * 0.35, t.getWidth() * 0.4, 0.0);
            }
        }
        YANKED.values().removeIf(y -> !y.target.isAlive() || y.target.getWorld().getTime() - y.at > GrappleConfig.FINISHER_WINDOW + 2);
        long tick = server.getTicks();
        KICK_CD.values().removeIf(t -> tick - t > 40);

        // 몸을 끄는 줄: 낙하 면제 + 스윙 킥 + 모듈
        for (Iterator<Map.Entry<UUID, GrappleLineEntity>> it = MAIN.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, GrappleLineEntity> en = it.next();
            GrappleLineEntity line = en.getValue();
            if (line.isRemoved() || line.isRetracting()) {
                it.remove();
                LAST_POS.remove(en.getKey());
                continue;
            }
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(en.getKey());
            if (p == null) {
                line.discard();
                it.remove();
                continue;
            }
            if (!line.isAttached()) continue;
            MaulLogic.grantSafeFall(p);
            p.fallDistance = 0;
            Vec3d now = p.getPos();
            Vec3d last = LAST_POS.put(p.getUuid(), now);
            if (line.getKind() != GrappleLineEntity.KIND_SLING && last != null) swingKick(p, now.subtract(last), tick);
            if (line.getKind() == GrappleLineEntity.KIND_SWING) {
                Vec3d a = line.getAnchor();
                GrappleModules.forEachActive(p, m -> m.onSwingTick(p, a));
            }
        }
    }

    private static void swingKick(ServerPlayerEntity p, Vec3d motion, long tick) {
        double speed = motion.length();
        if (speed < GrappleConfig.KICK_SPEED || speed > 6) return;
        ServerWorld w = p.getServerWorld();
        Box box = p.getBoundingBox().stretch(motion.multiply(0.5)).expand(0.5);
        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, box, le -> Lightning.canPush(le, p))) {
            Long cd = KICK_CD.get(e.getId());
            if (cd != null && tick - cd < 12) continue;
            KICK_CD.put(e.getId(), tick);
            Vec3d dir = motion.normalize();
            if (Lightning.canHurt(e, p)) {
                e.damage(w.getDamageSources().playerAttack(p), GrappleConfig.KICK_BASE + (float) (GrappleConfig.KICK_PER_SPEED * speed));
            }
            e.setVelocity(e.getVelocity().add(dir.x * 1.1 * speed, 0.35, dir.z * 1.1 * speed));
            e.velocityModified = true;
            w.playSound(null, e.getX(), e.getY(), e.getZ(), GrappleSounds.KICK, SoundCategory.PLAYERS, 1.0f, 0.9f);
            w.spawnParticles(ParticleTypes.SWEEP_ATTACK, e.getX(), e.getBodyY(0.5), e.getZ(), 1, 0, 0, 0, 0);
            GrappleNet.broadcastAnimation(p, GrappleNet.ANIM_KICK);
        }
    }
}
