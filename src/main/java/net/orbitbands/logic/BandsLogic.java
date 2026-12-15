package net.orbitbands.logic;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ExplosiveProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.orbitbands.BandsConfig;
import net.orbitbands.entity.RingLashEntity;
import net.orbitbands.entity.RingProjectileEntity;
import net.orbitbands.entity.RingPulseEntity;
import net.orbitbands.entity.RingWhipEntity;
import net.orbitbands.item.OrbitBandsItem;
import net.orbitbands.network.ModPackets;
import net.orbitbands.registry.ModSounds;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 궤도 고리의 서버 동작 전부.
 * 날아간 고리·채찍은 시전자별로 추적해 "남은 고리 수"의 기준으로 삼는다 (아이템 NBT 는 화면 표시용 사본).
 *
 * 빛깔이 곧 스킬 세트다 (J 로 전환).
 *  금빛 (유수)  : 휘어 흐르는 사출 · 흐르는 채찍/그래플(V) · 앞쪽 회전 방어 · 십환 일제 사격(N)
 *  푸른빛 (뇌광): 곧은 사출 + 코앞의 적은 고리 주먹 · 번개 사슬 휩쓸기(V) · 사방 번개 돔 · 뇌격 강하(N)
 */
public final class BandsLogic {
    private BandsLogic() {}

    public static final int ACTION_FIRE = 0;
    public static final int ACTION_WHIP = 1;
    public static final int ACTION_AIR_STEP = 2;
    public static final int ACTION_VOLLEY = 3;
    public static final int ACTION_FORM = 4;
    public static final int ACTION_TINT = 5;

    private static final Map<UUID, List<Entity>> OUT = new HashMap<>();
    private static final Map<UUID, Long> LAST_FIRE = new HashMap<>();
    private static final Map<UUID, Long> VOLLEY_READY = new HashMap<>();
    private static final Map<UUID, Long> CHARGING = new HashMap<>();
    private static final Map<UUID, Integer> AIR_STEPS = new HashMap<>();
    private static final Map<UUID, Integer> FIRE_COUNT = new HashMap<>();
    private static final Map<UUID, Long> LAST_PUNCH = new HashMap<>();
    private static final Map<UUID, Boolean> LASH_SIDE = new HashMap<>();
    private static final Map<UUID, Long> SLAM_READY = new HashMap<>();
    /** 뇌격 강하 진행: [단계, 단계 시작 시각]. */
    private static final Map<UUID, long[]> SLAM = new HashMap<>();
    /** 착지 직후 낙하 피해를 없애는 기한. */
    private static final Map<UUID, Long> NO_FALL_UNTIL = new HashMap<>();
    /**
     * 공중 발판·뇌격 강하·그래플을 쓴 뒤 "다음 착지까지" 낙하 피해 없음. 값은 등록한 시각.
     * 쓰자마자(아직 땅을 떠나기 전) 지워지지 않게 5틱 유예를 둔다. 착지 판정(낙하 피해 계산)은 이동 패킷 처리 중에
     * 일어나고 지우는 건 틱 끝이라, 착지하는 그 순간에는 아직 등록되어 있다.
     */
    private static final Map<UUID, Long> SAFE_FALL = new HashMap<>();
    private static final Set<UUID> DOME_UP = new HashSet<>();

    /** 다음 착지까지 낙하 피해를 없앤다 (그래플 등에서도 부름). */
    public static void grantSafeFall(PlayerEntity p) {
        SAFE_FALL.put(p.getUuid(), p.getWorld().getTime());
    }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(BandsLogic::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.player.getUuid();
            List<Entity> list = OUT.remove(id);
            if (list != null) new ArrayList<>(list).forEach(Entity::discard);
            CHARGING.remove(id);
            AIR_STEPS.remove(id);
            SLAM.remove(id);
            NO_FALL_UNTIL.remove(id);
            SAFE_FALL.remove(id);
            DOME_UP.remove(id);
        });
    }

    // ───────────────────────── 추적 ─────────────────────────

    private static int weight(Entity e) {
        return (e instanceof RingWhipEntity || e instanceof RingLashEntity) ? BandsConfig.WHIP_RINGS : 1;
    }

    private static void track(PlayerEntity owner, Entity e) {
        OUT.computeIfAbsent(owner.getUuid(), k -> new ArrayList<>()).add(e);
    }

    public static void untrack(Entity e) {
        for (List<Entity> list : OUT.values()) {
            if (list.remove(e)) return;
        }
    }

    public static int ringsOut(PlayerEntity p) {
        List<Entity> list = OUT.get(p.getUuid());
        if (list == null) return 0;
        list.removeIf(Entity::isRemoved);
        int n = 0;
        for (Entity e : list) n += weight(e);
        return Math.min(BandsConfig.RING_COUNT, n);
    }

    public static int available(PlayerEntity p) {
        return BandsConfig.RING_COUNT - ringsOut(p);
    }

    @Nullable
    public static RingWhipEntity activeWhip(PlayerEntity p) {
        List<Entity> list = OUT.get(p.getUuid());
        if (list == null) return null;
        for (Entity e : list) if (e instanceof RingWhipEntity w && !w.isRemoved()) return w;
        return null;
    }

    public static boolean isCharging(PlayerEntity p) {
        return CHARGING.containsKey(p.getUuid());
    }

    public static boolean isSlamming(PlayerEntity p) {
        return SLAM.containsKey(p.getUuid());
    }

    /** 뇌격 강하 중이거나 막 착지했으면 낙하 피해가 없다 (믹스인에서 호출). */
    public static boolean ignoresFall(LivingEntity e) {
        if (!(e instanceof PlayerEntity p)) return false;
        if (SLAM.containsKey(p.getUuid()) || SAFE_FALL.containsKey(p.getUuid())) return true;
        Long until = NO_FALL_UNTIL.get(p.getUuid());
        return until != null && p.getWorld().getTime() <= until;
    }

    private static void syncOut(PlayerEntity p) {
        ItemStack s = OrbitBandsItem.held(p);
        if (!s.isEmpty()) OrbitBandsItem.setOut(s, ringsOut(p));
    }

    // ───────────────────────── 위치 ─────────────────────────

    /** 고리가 돌아갈 자리: 손목 착용이면 손목, 공중 부유면 등 뒤 궤도의 자기 칸. */
    public static Vec3d homePosition(PlayerEntity p, int slot) {
        ItemStack s = OrbitBandsItem.held(p);
        if (!s.isEmpty() && OrbitBandsItem.getForm(s) == OrbitBandsItem.FORM_ORBIT) {
            return haloSlot(p, slot, 0f);
        }
        boolean left = (slot % 2) == 1;
        return handPosition(p, left);
    }

    /** 손목 위치 (대략). left 는 몸의 왼쪽 팔. */
    public static Vec3d handPosition(PlayerEntity p, boolean leftArm) {
        float yaw = p.bodyYaw * MathHelper.RADIANS_PER_DEGREE;
        Vec3d fwd = new Vec3d(-MathHelper.sin(yaw), 0, MathHelper.cos(yaw));
        Vec3d right = new Vec3d(-fwd.z, 0, fwd.x);
        double side = leftArm ? 0.36 : -0.36;
        return p.getPos().add(0, p.getHeight() * 0.52, 0).add(right.multiply(side)).add(fwd.multiply(0.3));
    }

    /** 등 뒤 궤도의 칸 위치. 클라이언트 렌더러와 같은 배치 (FormationRenderer 와 맞출 것). */
    public static Vec3d haloSlot(PlayerEntity p, int slot, float spin) {
        float yaw = p.bodyYaw * MathHelper.RADIANS_PER_DEGREE;
        Vec3d fwd = new Vec3d(-MathHelper.sin(yaw), 0, MathHelper.cos(yaw));
        Vec3d right = new Vec3d(-fwd.z, 0, fwd.x);
        Vec3d center = p.getPos().add(0, p.getHeight() * 0.72, 0).subtract(fwd.multiply(0.55));
        double a = spin + slot * (Math.PI * 2 / BandsConfig.RING_COUNT);
        return center.add(right.multiply(Math.cos(a) * 0.75)).add(0, Math.sin(a) * 0.75, 0);
    }

    // ───────────────────────── 동작 ─────────────────────────

    public static void handle(ServerPlayerEntity p, int action) {
        if (!p.isAlive() || p.isSpectator()) return;
        ItemStack stack = OrbitBandsItem.held(p);
        if (stack.isEmpty()) return;
        boolean azure = OrbitBandsItem.isAzure(stack);
        switch (action) {
            case ACTION_FIRE -> {
                if (!(azure && tryPunch(p, stack))) fire(p, stack);
            }
            case ACTION_WHIP -> {
                if (azure) lash(p, stack);
                else whip(p, stack);
            }
            case ACTION_AIR_STEP -> airStep(p, stack);
            case ACTION_VOLLEY -> {
                if (azure) startSlam(p, stack);
                else startVolley(p, stack);
            }
            case ACTION_FORM -> toggleForm(p, stack);
            case ACTION_TINT -> toggleTint(p, stack);
            default -> { }
        }
    }

    private static void fire(ServerPlayerEntity p, ItemStack stack) {
        ServerWorld world = p.getServerWorld();
        long now = world.getTime();
        Long last = LAST_FIRE.get(p.getUuid());
        if (last != null && now - last < BandsConfig.FIRE_INTERVAL && now >= last) return;
        if (isCharging(p) || available(p) <= 0) return;
        LAST_FIRE.put(p.getUuid(), now);

        int count = FIRE_COUNT.merge(p.getUuid(), 1, Integer::sum);
        boolean leftArm = (count % 2) == 0;          // 오른팔 → 왼팔 번갈아
        int slot = firstFreeSlot(p, leftArm);
        int tint = OrbitBandsItem.getTint(stack);
        Vec3d look = p.getRotationVec(1.0f);
        Vec3d origin = OrbitBandsItem.getForm(stack) == OrbitBandsItem.FORM_ORBIT
                ? haloSlot(p, slot, 0f)
                : handPosition(p, leftArm).add(look.multiply(0.4));
        // 조준점(시선 끝)으로 향하게 해서 손목/궤도 어디서 나가도 십자선에 맞는다
        Vec3d aim = aimPoint(p, 48.0);
        Vec3d dir = aim.subtract(origin).normalize();
        double speed = tint == OrbitBandsItem.TINT_AZURE ? BandsConfig.RING_SPEED_AZURE : BandsConfig.RING_SPEED;
        double curve = (leftArm ? -1.0 : 1.0) * (tint == OrbitBandsItem.TINT_AZURE ? BandsConfig.AZURE_CURVE_SCALE : 1.0);
        RingProjectileEntity ring = new RingProjectileEntity(world, p, tint, slot, dir, speed, curve, false);
        ring.setPosition(origin.x, origin.y - RingProjectileEntity.CENTER_Y, origin.z);
        world.spawnEntity(ring);
        track(p, ring);
        syncOut(p);

        world.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.RING_FIRE, SoundCategory.PLAYERS, 0.9f,
                0.95f + world.random.nextFloat() * 0.2f);
        ModPackets.broadcastAnimation(p, leftArm ? ModPackets.ANIM_FIRE_LEFT : ModPackets.ANIM_FIRE_RIGHT);
    }

    private static int firstFreeSlot(PlayerEntity p, boolean leftArm) {
        Set<Integer> used = new HashSet<>();
        List<Entity> list = OUT.get(p.getUuid());
        if (list != null) for (Entity e : list) if (e instanceof RingProjectileEntity r) used.add(r.getSlot());
        int start = leftArm ? 1 : 0;
        for (int i = 0; i < BandsConfig.RING_COUNT; i++) {
            int s = (start + i * 2 + (i >= BandsConfig.RING_COUNT / 2 ? 1 : 0)) % BandsConfig.RING_COUNT;
            if (!used.contains(s)) return s;
        }
        for (int s = 0; s < BandsConfig.RING_COUNT; s++) if (!used.contains(s)) return s;
        return 0;
    }

    public static Vec3d aimPoint(PlayerEntity p, double range) {
        Vec3d eye = p.getEyePos();
        Vec3d far = eye.add(p.getRotationVec(1.0f).multiply(range));
        BlockHitResult r = p.getWorld().raycast(new RaycastContext(eye, far, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
        return r.getType() == HitResult.Type.MISS ? far : r.getPos();
    }

    private static void whip(ServerPlayerEntity p, ItemStack stack) {
        RingWhipEntity active = activeWhip(p);
        if (active != null) {
            active.release();
            return;
        }
        if (available(p) < BandsConfig.WHIP_RINGS || isCharging(p)) return;
        ServerWorld world = p.getServerWorld();
        RingWhipEntity whip = new RingWhipEntity(world, p, OrbitBandsItem.getTint(stack));
        world.spawnEntity(whip);
        track(p, whip);
        syncOut(p);
        world.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.WHIP_CRACK, SoundCategory.PLAYERS, 0.6f, 1.3f);
        ModPackets.broadcastAnimation(p, ModPackets.ANIM_WHIP);
    }

    private static void airStep(ServerPlayerEntity p, ItemStack stack) {
        if (p.isOnGround() || p.isTouchingWater() || p.getAbilities().flying || p.hasVehicle() || p.isFallFlying() || isSlamming(p)) return;
        int used = AIR_STEPS.getOrDefault(p.getUuid(), 0);
        if (used >= BandsConfig.AIR_STEPS) return;
        AIR_STEPS.put(p.getUuid(), used + 1);

        Vec3d look = p.getRotationVec(1.0f);
        Vec3d flat = new Vec3d(look.x, 0, look.z);
        flat = flat.lengthSquared() < 1.0E-4 ? Vec3d.ZERO : flat.normalize();
        Vec3d v = p.getVelocity();
        p.setVelocity(v.x * 0.6 + flat.x * BandsConfig.AIR_STEP_FORWARD, BandsConfig.AIR_STEP_UP, v.z * 0.6 + flat.z * BandsConfig.AIR_STEP_FORWARD);
        p.velocityModified = true;
        p.fallDistance = 0f;
        grantSafeFall(p);   // 공중 발판을 쓴 뒤에는 착지할 때까지 낙하 피해 없음

        ServerWorld world = p.getServerWorld();
        int tint = OrbitBandsItem.getTint(stack);
        world.spawnEntity(RingPulseEntity.create(world, p.getX(), p.getY() - 0.05, p.getZ(), RingPulseEntity.STEP, tint, 0f, -90f, 1.1f));
        world.spawnParticles(Targets.dust(tint, 1.2f), p.getX(), p.getY(), p.getZ(), 14, 0.45, 0.02, 0.45, 0);
        world.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.AIR_STEP, SoundCategory.PLAYERS, 0.9f,
                1.0f + used * 0.12f);
        ModPackets.broadcastAnimation(p, ModPackets.ANIM_AIR_STEP);
    }

    private static void startVolley(ServerPlayerEntity p, ItemStack stack) {
        ServerWorld world = p.getServerWorld();
        long now = world.getTime();
        if (isCharging(p)) return;
        Long ready = VOLLEY_READY.get(p.getUuid());
        if (ready != null && now < ready) {
            p.sendMessage(Text.translatable("message.orbit_bands.volley_cooldown", (int) Math.ceil((ready - now) / 20.0)), true);
            return;
        }
        if (available(p) < 1) {
            p.sendMessage(Text.translatable("message.orbit_bands.no_rings"), true);
            return;
        }
        CHARGING.put(p.getUuid(), now);
        OrbitBandsItem.setChargeStart(stack, now);
        world.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.VOLLEY_CHARGE, SoundCategory.PLAYERS, 1.0f, 1.0f);
    }

    // ───────────────────────── 푸른빛 (뇌광) ─────────────────────────

    /** 코앞(십자선)에 적이 있으면 고리를 주먹에 겹쳐 감아 강타한다. 고리는 날아가지 않는다. */
    private static boolean tryPunch(ServerPlayerEntity p, ItemStack stack) {
        ServerWorld world = p.getServerWorld();
        long now = world.getTime();
        if (isCharging(p) || isSlamming(p)) return false;
        Vec3d eye = p.getEyePos();
        Vec3d look = p.getRotationVec(1.0f);
        Vec3d end = eye.add(look.multiply(BandsConfig.PUNCH_RANGE));
        BlockHitResult block = world.raycast(new RaycastContext(eye, end, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
        if (block.getType() != HitResult.Type.MISS) end = block.getPos();
        EntityHitResult eh = ProjectileUtil.raycast(p, eye, end, p.getBoundingBox().stretch(end.subtract(eye)).expand(1.0),
                e -> e instanceof LivingEntity le && le.isAlive() && !e.isSpectator() && !Targets.isProtected(e)
                        && !Targets.isFriendly(e, p) && !(e instanceof PlayerEntity o && !p.shouldDamagePlayer(o)), end.squaredDistanceTo(eye));
        if (eh == null) return false;
        Long last = LAST_PUNCH.get(p.getUuid());
        if (last != null && now - last < BandsConfig.PUNCH_INTERVAL && now >= last) return true; // 주먹 쿨 중엔 사출도 안 함
        LAST_PUNCH.put(p.getUuid(), now);
        LAST_FIRE.put(p.getUuid(), now);

        LivingEntity target = (LivingEntity) eh.getEntity();
        int count = FIRE_COUNT.merge(p.getUuid(), 1, Integer::sum);
        boolean leftArm = (count % 2) == 0;
        target.timeUntilRegen = 0;
        if (target.damage(p.getDamageSources().playerAttack(p), BandsConfig.PUNCH_DAMAGE)) {
            target.takeKnockback(BandsConfig.PUNCH_KNOCKBACK, -look.x, -look.z);
            target.addVelocity(0, BandsConfig.PUNCH_LIFT, 0);
            target.velocityModified = true;
        }
        Vec3d c = eh.getPos();
        Vec3d fist = handPosition(p, leftArm).add(look.multiply(0.5));
        world.spawnEntity(RingPulseEntity.create(world, fist.x, fist.y, fist.z, RingPulseEntity.PUNCH, OrbitBandsItem.TINT_AZURE,
                p.getYaw(), p.getPitch(), 1.0f));
        world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 26, 0.25, 0.3, 0.25, 0.7);
        world.spawnParticles(Targets.dust(OrbitBandsItem.TINT_AZURE, 1.6f), c.x, c.y, c.z, 12, 0.3, 0.3, 0.3, 0);
        world.spawnParticles(ParticleTypes.FLASH, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        world.playSound(null, c.x, c.y, c.z, ModSounds.PUNCH, SoundCategory.PLAYERS, 1.1f, 0.9f + world.random.nextFloat() * 0.2f);
        ModPackets.broadcastAnimation(p, leftArm ? ModPackets.ANIM_PUNCH_LEFT : ModPackets.ANIM_PUNCH_RIGHT);
        return true;
    }

    /** 번개 사슬 휩쓸기: 고리 다섯 개가 번개로 이어져 앞쪽 150도를 휩쓴다. 방향은 번갈아. */
    private static void lash(ServerPlayerEntity p, ItemStack stack) {
        if (available(p) < BandsConfig.WHIP_RINGS || isCharging(p) || isSlamming(p)) return;
        for (Entity e : OUT.getOrDefault(p.getUuid(), List.of())) if (e instanceof RingLashEntity && !e.isRemoved()) return;
        ServerWorld world = p.getServerWorld();
        boolean side = !LASH_SIDE.getOrDefault(p.getUuid(), false);
        LASH_SIDE.put(p.getUuid(), side);
        RingLashEntity lash = new RingLashEntity(world, p, side);
        world.spawnEntity(lash);
        track(p, lash);
        syncOut(p);
        world.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.WHIP_CRACK, SoundCategory.PLAYERS, 0.8f, 0.8f);
        ModPackets.broadcastAnimation(p, side ? ModPackets.ANIM_LASH : ModPackets.ANIM_LASH_BACK);
    }

    /** 뇌격 강하: 땅에서는 뛰어오른 뒤 내리꽂고, 공중에서는 바로 내리꽂는다. */
    private static void startSlam(ServerPlayerEntity p, ItemStack stack) {
        ServerWorld world = p.getServerWorld();
        long now = world.getTime();
        long[] st = SLAM.get(p.getUuid());
        if (st != null) {
            // 도약 중에 한 번 더 누르면 바로 내리꽂는다
            if (st[0] == OrbitBandsItem.SLAM_LEAP && now - st[1] >= 2) beginDive(p, stack, now);
            return;
        }
        if (isCharging(p)) return;
        if (p.getAbilities().flying || p.hasVehicle() || p.isFallFlying() || p.isTouchingWater()) return;
        Long ready = SLAM_READY.get(p.getUuid());
        if (ready != null && now < ready) {
            p.sendMessage(Text.translatable("message.orbit_bands.slam_cooldown", (int) Math.ceil((ready - now) / 20.0)), true);
            return;
        }
        SLAM_READY.put(p.getUuid(), now + BandsConfig.SLAM_COOLDOWN);
        grantSafeFall(p);
        if (p.isOnGround()) {
            Vec3d look = p.getRotationVec(1.0f);
            Vec3d flat = new Vec3d(look.x, 0, look.z);
            flat = flat.lengthSquared() < 1.0E-4 ? Vec3d.ZERO : flat.normalize();
            p.setVelocity(flat.x * BandsConfig.SLAM_LEAP_FORWARD, BandsConfig.SLAM_LEAP_UP, flat.z * BandsConfig.SLAM_LEAP_FORWARD);
            p.velocityModified = true;
            SLAM.put(p.getUuid(), new long[]{OrbitBandsItem.SLAM_LEAP, now});
            OrbitBandsItem.setSlam(stack, OrbitBandsItem.SLAM_LEAP);
            world.spawnEntity(RingPulseEntity.create(world, p.getX(), p.getY() + 0.05, p.getZ(), RingPulseEntity.STEP,
                    OrbitBandsItem.TINT_AZURE, 0f, -90f, 1.6f));
            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY() + 0.1, p.getZ(), 20, 0.5, 0.05, 0.5, 0.4);
            world.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.AIR_STEP, SoundCategory.PLAYERS, 1.0f, 0.7f);
            ModPackets.broadcastAnimation(p, ModPackets.ANIM_LEAP);
        } else {
            beginDive(p, stack, now);
        }
    }

    private static void beginDive(ServerPlayerEntity p, ItemStack stack, long now) {
        SLAM.put(p.getUuid(), new long[]{OrbitBandsItem.SLAM_DIVE, now});
        OrbitBandsItem.setSlam(stack, OrbitBandsItem.SLAM_DIVE);
        Vec3d look = p.getRotationVec(1.0f);
        p.setVelocity(look.x * 0.3, -BandsConfig.SLAM_DIVE_SPEED, look.z * 0.3);
        p.velocityModified = true;
        p.fallDistance = 0f;
        p.getServerWorld().playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.GRAPPLE_ZIP, SoundCategory.PLAYERS, 0.9f, 0.6f);
        ModPackets.broadcastAnimation(p, ModPackets.ANIM_SLAM);
    }

    private static void tickSlam(ServerPlayerEntity p, ItemStack stack, long[] st) {
        ServerWorld world = p.getServerWorld();
        long now = world.getTime();
        long t = now - st[1];
        p.fallDistance = 0f;
        if (st[0] == OrbitBandsItem.SLAM_LEAP) {
            if (t >= 6 && p.isOnGround()) {          // 천장에 막혀 바로 내려왔다 (클라이언트가 뜰 시간을 준다)
                slamImpact(p, stack, 0.6f);
            } else if (t >= BandsConfig.SLAM_LEAP_TICKS || (t >= 4 && p.getVelocity().y < 0.05)) {
                beginDive(p, stack, now);
            } else if (t % 2 == 0) {
                world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY() + p.getHeight() * 1.1, p.getZ(), 4, 0.3, 0.2, 0.3, 0.2);
            }
            return;
        }
        // 내리꽂기
        if (p.isOnGround() || p.isTouchingWater() || p.isClimbing() || p.getAbilities().flying || t > BandsConfig.SLAM_MAX_DIVE_TICKS) {
            slamImpact(p, stack, 1.0f);
            return;
        }
        Vec3d v = p.getVelocity();
        p.setVelocity(v.x * 0.9, -BandsConfig.SLAM_DIVE_SPEED, v.z * 0.9);
        p.velocityModified = true;
        world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY(), p.getZ(), 3, 0.2, 0.3, 0.2, 0.1);
    }

    private static void slamImpact(ServerPlayerEntity p, ItemStack stack, float power) {
        ServerWorld world = p.getServerWorld();
        SLAM.remove(p.getUuid());
        OrbitBandsItem.setSlam(stack, OrbitBandsItem.SLAM_NONE);
        NO_FALL_UNTIL.put(p.getUuid(), world.getTime() + 10);
        p.fallDistance = 0f;
        p.setVelocity(0, 0.05, 0);
        p.velocityModified = true;
        Vec3d c = p.getPos();
        double radius = BandsConfig.SLAM_RADIUS * (0.6 + 0.4 * power);

        for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(radius, 3.0, radius),
                le -> le != p && le.isAlive() && !Targets.isProtected(le) && !Targets.isFriendly(le, p))) {
            Vec3d to = e.getPos().subtract(c);
            double d = Math.sqrt(to.x * to.x + to.z * to.z);
            if (d > radius) continue;
            if (e instanceof PlayerEntity other && (!p.shouldDamagePlayer(other) || other.isSpectator())) continue;
            Vec3d out = d < 0.3 ? p.getRotationVec(1f) : new Vec3d(to.x / d, 0, to.z / d);
            float falloff = (float) (1.0 - 0.55 * d / radius);
            if (!Targets.isHostileMob(e, p) && !(e instanceof PlayerEntity)) {
                e.takeKnockback(BandsConfig.SLAM_KNOCKBACK * 0.5 * falloff, -out.x, -out.z);
                continue;
            }
            e.timeUntilRegen = 0;
            e.damage(p.getDamageSources().playerAttack(p), BandsConfig.SLAM_DAMAGE * falloff * power);
            e.takeKnockback(BandsConfig.SLAM_KNOCKBACK * falloff, -out.x, -out.z);
            e.addVelocity(0, 0.55 * falloff, 0);
            e.velocityModified = true;
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 40, 2, false, false, true));
        }

        int tint = OrbitBandsItem.TINT_AZURE;
        world.spawnEntity(RingPulseEntity.create(world, c.x, c.y + 0.08, c.z, RingPulseEntity.SLAM, tint, 0f, -90f, (float) radius));
        world.spawnParticles(ParticleTypes.EXPLOSION, c.x, c.y + 0.3, c.z, 3, 0.8, 0.1, 0.8, 0);
        world.spawnParticles(ParticleTypes.FLASH, c.x, c.y + 0.5, c.z, 1, 0, 0, 0, 0);
        // 흙먼지: 발밑 블록 조각이 사방으로 튄다 + 연기 고리
        BlockState ground = world.getBlockState(BlockPos.ofFloored(c.x, c.y - 0.2, c.z));
        for (int i = 0; i < 48; i++) {
            double a = Math.PI * 2 * i / 48;
            double r = 0.6 + world.random.nextDouble() * radius * 0.5;
            double x = c.x + Math.cos(a) * r, z = c.z + Math.sin(a) * r;
            if (!ground.isAir()) {
                world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, ground), x, c.y + 0.1, z, 2,
                        Math.cos(a) * 0.3, 0.3, Math.sin(a) * 0.3, 0.25);
            }
            world.spawnParticles(ParticleTypes.CLOUD, x, c.y + 0.2, z, 0, Math.cos(a) * 0.5, 0.05, Math.sin(a) * 0.5, 1.0);
            if (i % 3 == 0) world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, x, c.y + 0.3, z, 3, 0.1, 0.2, 0.1, 0.5);
        }
        world.spawnParticles(Targets.dust(tint, 2.0f), c.x, c.y + 0.4, c.z, 40, radius * 0.4, 0.3, radius * 0.4, 0);
        world.playSound(null, c.x, c.y, c.z, ModSounds.SLAM, SoundCategory.PLAYERS, 1.4f, 1.0f);
        world.playSound(null, c.x, c.y, c.z, ModSounds.SHOCKWAVE, SoundCategory.PLAYERS, 1.0f, 0.8f);
        ModPackets.broadcastAnimation(p, ModPackets.ANIM_SLAM_LAND);
    }

    /** 번개 돔: 반구 안으로 들어오는 투사체는 사방 어디서든 튕겨내고, 안에 들어온 적은 밀어낸다. */
    private static void tickDome(ServerPlayerEntity p, ItemStack stack) {
        ServerWorld world = p.getServerWorld();
        int tint = OrbitBandsItem.TINT_AZURE;
        Vec3d center = p.getPos();
        long now = world.getTime();
        double r = BandsConfig.DOME_RADIUS;
        if (DOME_UP.add(p.getUuid())) {
            world.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.DOME, SoundCategory.PLAYERS, 1.0f, 1.0f);
            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY() + 0.2, p.getZ(), 30, r * 0.5, 0.1, r * 0.5, 0.3);
        }

        for (ProjectileEntity proj : world.getEntitiesByClass(ProjectileEntity.class, p.getBoundingBox().expand(r + 1.5), e -> e.isAlive()
                && !(e instanceof RingProjectileEntity) && !(e instanceof RingWhipEntity) && !(e instanceof RingLashEntity) && e.getOwner() != p)) {
            Vec3d rel = proj.getPos().subtract(center);
            if (rel.y < -0.5) continue;
            double d = rel.length();
            if (d > r + 0.8 || d < 0.01) continue;
            Vec3d v = proj.getVelocity();
            Vec3d n = rel.normalize();
            if (v.lengthSquared() < 1.0E-4 || v.dotProduct(n) >= 0) continue;   // 다가오는 것만
            Vec3d out = v.subtract(n.multiply(2 * v.dotProduct(n))).multiply(BandsConfig.DOME_REFLECT_SPEEDUP);
            proj.setVelocity(out);
            proj.setOwner(p);
            if (proj instanceof ExplosiveProjectileEntity ex) {
                Vec3d pw = out.normalize().multiply(0.1);
                ex.powerX = pw.x;
                ex.powerY = pw.y;
                ex.powerZ = pw.z;
            }
            proj.velocityModified = true;
            Vec3d hitAt = center.add(n.multiply(r));
            float yaw = (float) (MathHelper.atan2(-n.x, n.z) * MathHelper.DEGREES_PER_RADIAN);
            float pitch = (float) (-Math.asin(MathHelper.clamp(n.y, -1, 1)) * MathHelper.DEGREES_PER_RADIAN);
            world.spawnEntity(RingPulseEntity.create(world, hitAt.x, hitAt.y, hitAt.z, RingPulseEntity.DEFLECT, tint, yaw, pitch, 1.1f));
            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, hitAt.x, hitAt.y, hitAt.z, 14, 0.15, 0.15, 0.15, 0.5);
            world.playSound(null, hitAt.x, hitAt.y, hitAt.z, ModSounds.GUARD_DEFLECT, SoundCategory.PLAYERS, 1.0f, 0.8f + world.random.nextFloat() * 0.2f);
        }

        if (now % BandsConfig.DOME_PULSE_INTERVAL == 0) {
            world.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.GUARD_HUM, SoundCategory.PLAYERS, 0.5f, 0.75f);
            for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(r + 0.5),
                    le -> Targets.isEnemyOf(le, p))) {
                Vec3d to = e.getPos().subtract(center);
                double d = Math.sqrt(to.x * to.x + to.z * to.z);
                if (d > r + e.getWidth() * 0.5 || to.y > r || to.y < -1.0) continue;
                Vec3d out = d < 0.1 ? p.getRotationVec(1f) : new Vec3d(to.x / d, 0, to.z / d);
                e.timeUntilRegen = 0;
                e.damage(p.getDamageSources().playerAttack(p), BandsConfig.DOME_PULSE_DAMAGE);
                e.takeKnockback(BandsConfig.DOME_PUSH, -out.x, -out.z);
                Vec3d c = e.getBoundingBox().getCenter();
                world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 10, 0.25, 0.3, 0.25, 0.4);
            }
        }
    }

    private static void toggleForm(ServerPlayerEntity p, ItemStack stack) {
        int form = OrbitBandsItem.getForm(stack) == OrbitBandsItem.FORM_ORBIT ? OrbitBandsItem.FORM_WORN : OrbitBandsItem.FORM_ORBIT;
        OrbitBandsItem.setForm(stack, form);
        ServerWorld world = p.getServerWorld();
        int tint = OrbitBandsItem.getTint(stack);
        world.spawnEntity(RingPulseEntity.create(world, p.getX(), p.getY() + p.getHeight() * 0.6, p.getZ(), RingPulseEntity.SWITCH, tint, 0f, -90f, 1.6f));
        world.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.FORM_SWITCH, SoundCategory.PLAYERS, 1.0f, form == OrbitBandsItem.FORM_ORBIT ? 1.1f : 0.9f);
        p.sendMessage(Text.translatable(form == OrbitBandsItem.FORM_ORBIT ? "message.orbit_bands.form.orbit" : "message.orbit_bands.form.worn"), true);
        ModPackets.broadcastAnimation(p, ModPackets.ANIM_FORM);
    }

    private static void toggleTint(ServerPlayerEntity p, ItemStack stack) {
        int tint = OrbitBandsItem.getTint(stack) == OrbitBandsItem.TINT_AZURE ? OrbitBandsItem.TINT_EMBER : OrbitBandsItem.TINT_AZURE;
        OrbitBandsItem.setTint(stack, tint);
        ServerWorld world = p.getServerWorld();
        world.spawnEntity(RingPulseEntity.create(world, p.getX(), p.getY() + 0.1, p.getZ(), RingPulseEntity.SWITCH, tint, 0f, -90f, 2.2f));
        world.spawnParticles(Targets.dust(tint, 1.6f), p.getX(), p.getY() + 1.0, p.getZ(), 30, 0.6, 0.8, 0.6, 0);
        world.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.TINT_SWITCH, SoundCategory.PLAYERS, 1.0f, tint == OrbitBandsItem.TINT_AZURE ? 1.15f : 0.9f);
        p.sendMessage(Text.translatable(tint == OrbitBandsItem.TINT_AZURE ? "message.orbit_bands.tint.azure" : "message.orbit_bands.tint.ember"), true);
        if (tint == OrbitBandsItem.TINT_AZURE) {
            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY() + 1.0, p.getZ(), 40, 0.7, 0.9, 0.7, 0.5);
        } else {
            world.spawnParticles(ParticleTypes.SMALL_FLAME, p.getX(), p.getY() + 1.0, p.getZ(), 24, 0.6, 0.8, 0.6, 0.03);
        }
        ModPackets.broadcastAnimation(p, ModPackets.ANIM_TINT);
    }

    /** 고리가 손으로 돌아옴. */
    public static void onRingReturned(PlayerEntity owner, RingProjectileEntity ring) {
        untrack(ring);
        syncOut(owner);
        owner.getWorld().playSound(null, owner.getX(), owner.getY(), owner.getZ(), ModSounds.RING_RETURN, SoundCategory.PLAYERS,
                0.5f, 1.2f + owner.getRandom().nextFloat() * 0.3f);
    }

    // ───────────────────────── 매 틱 ─────────────────────────

    private static void tick(MinecraftServer server) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (p.isOnGround() || p.isTouchingWater() || p.isClimbing()) {
                AIR_STEPS.remove(p.getUuid());
                Long since = SAFE_FALL.get(p.getUuid());
                if (since != null && p.getWorld().getTime() - since >= 5 && !SLAM.containsKey(p.getUuid())) {
                    SAFE_FALL.remove(p.getUuid());
                }
            }
            if (!OrbitBandsItem.isGuarding(p)) DOME_UP.remove(p.getUuid());
            // 보험: 보호 중에는 쌓인 낙하 거리 자체를 매 틱 지운다
            if (!p.isOnGround() && (SAFE_FALL.containsKey(p.getUuid()) || SLAM.containsKey(p.getUuid()))) p.fallDistance = 0f;

            ItemStack stack = OrbitBandsItem.held(p);
            Long chargeStart = CHARGING.get(p.getUuid());
            if (chargeStart != null) {
                if (stack.isEmpty() || !p.isAlive()) {
                    CHARGING.remove(p.getUuid());
                } else {
                    tickCharge(p, stack, chargeStart);
                }
            }
            long[] slam = SLAM.get(p.getUuid());
            if (slam != null) {
                if (stack.isEmpty() || !p.isAlive() || p.hasVehicle()) {
                    SLAM.remove(p.getUuid());
                    grantSafeFall(p);
                    if (!stack.isEmpty()) OrbitBandsItem.setSlam(stack, OrbitBandsItem.SLAM_NONE);
                } else {
                    tickSlam(p, stack, slam);
                }
            }
            if (!stack.isEmpty() && OrbitBandsItem.isGuarding(p)) {
                if (OrbitBandsItem.isAzure(stack)) tickDome(p, stack);
                else tickGuard(p, stack);
            }
        }
    }

    private static void tickCharge(ServerPlayerEntity p, ItemStack stack, long start) {
        ServerWorld world = p.getServerWorld();
        long t = world.getTime() - start;
        int tint = OrbitBandsItem.getTint(stack);
        if (t % 4 == 0) {
            Vec3d c = p.getEyePos().add(p.getRotationVec(1f).multiply(1.4));
            world.spawnParticles(Targets.dust(tint, 1.0f), c.x, c.y, c.z, 6, 0.8, 0.8, 0.8, 0);
        }
        if (t < BandsConfig.VOLLEY_CHARGE_TICKS) return;
        CHARGING.remove(p.getUuid());
        OrbitBandsItem.setChargeStart(stack, 0L);
        fireVolley(p, stack);
    }

    /** 원형 진형의 고리들을 시선 끝 한 점으로 일제히 쏘고, 전방에 충격파를 낸다. */
    private static void fireVolley(ServerPlayerEntity p, ItemStack stack) {
        ServerWorld world = p.getServerWorld();
        int tint = OrbitBandsItem.getTint(stack);
        Vec3d look = p.getRotationVec(1.0f);
        Vec3d eye = p.getEyePos();
        Vec3d aim = aimPoint(p, 48.0);
        Vec3d up = Math.abs(look.y) > 0.95 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0);
        Vec3d right = look.crossProduct(up).normalize();
        Vec3d up2 = right.crossProduct(look).normalize();
        Vec3d center = eye.add(look.multiply(1.4));

        int n = available(p);
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / BandsConfig.RING_COUNT;
            Vec3d origin = center.add(right.multiply(Math.cos(a) * BandsConfig.VOLLEY_FORMATION_RADIUS))
                    .add(up2.multiply(Math.sin(a) * BandsConfig.VOLLEY_FORMATION_RADIUS));
            Vec3d dir = aim.subtract(origin).normalize();
            RingProjectileEntity ring = new RingProjectileEntity(world, p, tint, i, dir, BandsConfig.VOLLEY_SPEED, (i % 2 == 0) ? 0.4 : -0.4, true);
            ring.setPosition(origin.x, origin.y - RingProjectileEntity.CENTER_Y, origin.z);
            world.spawnEntity(ring);
            track(p, ring);
        }
        syncOut(p);

        // 충격파: 전방 부채꼴
        for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(BandsConfig.SHOCKWAVE_RANGE),
                le -> le != p && le.isAlive() && !Targets.isProtected(le))) {
            Vec3d to = e.getBoundingBox().getCenter().subtract(eye);
            double d = to.length();
            if (d > BandsConfig.SHOCKWAVE_RANGE || (d > 1.0 && to.normalize().dotProduct(look) < BandsConfig.SHOCKWAVE_CONE_COS)) continue;
            if (e instanceof PlayerEntity other && !p.shouldDamagePlayer(other)) continue;
            if (!Targets.isHostileMob(e, p) && !(e instanceof PlayerEntity)) {
                // 동물 등은 밀기만
                e.takeKnockback(BandsConfig.SHOCKWAVE_KNOCKBACK * 0.5, -look.x, -look.z);
                continue;
            }
            float falloff = (float) (1.0 - 0.5 * d / BandsConfig.SHOCKWAVE_RANGE);
            e.timeUntilRegen = 0;
            e.damage(p.getDamageSources().playerAttack(p), BandsConfig.SHOCKWAVE_DAMAGE * falloff);
            e.takeKnockback(BandsConfig.SHOCKWAVE_KNOCKBACK * falloff, -look.x, -look.z);
            e.addVelocity(0, 0.25, 0);
            e.velocityModified = true;
        }
        float yaw = p.getYaw(), pitch = p.getPitch();
        world.spawnEntity(RingPulseEntity.create(world, center.x, center.y, center.z, RingPulseEntity.SHOCKWAVE, tint, yaw, pitch, 4.5f));
        for (int i = 0; i < 40; i++) {
            Vec3d d = look.multiply(0.6 + world.random.nextDouble() * 1.4)
                    .add(right.multiply(world.random.nextGaussian() * 0.5)).add(up2.multiply(world.random.nextGaussian() * 0.5));
            world.spawnParticles(Targets.dust(tint, 1.8f), center.x, center.y, center.z, 0, d.x, d.y, d.z, 0.6);
        }
        world.spawnParticles(ParticleTypes.EXPLOSION, center.x + look.x * 2, center.y + look.y * 2, center.z + look.z * 2, 1, 0, 0, 0, 0);
        world.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.VOLLEY_FIRE, SoundCategory.PLAYERS, 1.2f, 1.0f);
        world.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.SHOCKWAVE, SoundCategory.PLAYERS, 1.1f, 1.0f);
        p.addVelocity(-look.x * 0.35, 0.05, -look.z * 0.35); // 반동
        p.velocityModified = true;
        VOLLEY_READY.put(p.getUuid(), world.getTime() + BandsConfig.VOLLEY_COOLDOWN);
        ModPackets.broadcastAnimation(p, ModPackets.ANIM_VOLLEY);
    }

    /** 회전 방어: 투사체 반사 + 주기적인 근접 펄스. */
    private static void tickGuard(ServerPlayerEntity p, ItemStack stack) {
        ServerWorld world = p.getServerWorld();
        int tint = OrbitBandsItem.getTint(stack);
        Vec3d look = p.getRotationVec(1.0f);
        Vec3d chest = p.getPos().add(0, p.getHeight() * 0.6, 0);
        long now = world.getTime();

        Box box = p.getBoundingBox().expand(BandsConfig.GUARD_REFLECT_RANGE);
        for (ProjectileEntity proj : world.getEntitiesByClass(ProjectileEntity.class, box, e -> e.isAlive()
                && !(e instanceof RingProjectileEntity) && !(e instanceof RingWhipEntity) && e.getOwner() != p)) {
            Vec3d rel = proj.getPos().subtract(chest);
            Vec3d v = proj.getVelocity();
            if (v.lengthSquared() < 1.0E-4 || v.dotProduct(rel) >= 0) continue;          // 다가오는 것만
            if (rel.lengthSquared() > 1.0E-4 && rel.normalize().dotProduct(look) < 0.1) continue; // 앞쪽만
            Vec3d out = look.multiply(v.length() * BandsConfig.GUARD_REFLECT_SPEEDUP);
            proj.setVelocity(out);
            proj.setOwner(p);
            if (proj instanceof ExplosiveProjectileEntity ex) {
                Vec3d pw = look.multiply(0.1);
                ex.powerX = pw.x;
                ex.powerY = pw.y;
                ex.powerZ = pw.z;
            }
            proj.velocityModified = true;
            world.spawnEntity(RingPulseEntity.create(world, proj.getX(), proj.getY(), proj.getZ(), RingPulseEntity.DEFLECT, tint, p.getYaw(), p.getPitch(), 0.7f));
            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, proj.getX(), proj.getY(), proj.getZ(), 10, 0.1, 0.1, 0.1, 0.4);
            world.playSound(null, proj.getX(), proj.getY(), proj.getZ(), ModSounds.GUARD_DEFLECT, SoundCategory.PLAYERS, 1.0f, 1.0f + world.random.nextFloat() * 0.2f);
        }

        if (now % BandsConfig.GUARD_PULSE_INTERVAL == 0) {
            world.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.GUARD_HUM, SoundCategory.PLAYERS, 0.5f, 1.0f);
            for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(BandsConfig.GUARD_PULSE_RANGE),
                    le -> Targets.isEnemyOf(le, p))) {
                Vec3d to = e.getBoundingBox().getCenter().subtract(chest);
                if (to.length() > BandsConfig.GUARD_PULSE_RANGE + e.getWidth() * 0.5) continue;
                if (to.lengthSquared() > 0.25 && to.normalize().dotProduct(look) < 0.3) continue;
                e.timeUntilRegen = 0;
                e.damage(p.getDamageSources().playerAttack(p), BandsConfig.GUARD_PULSE_DAMAGE);
                e.takeKnockback(BandsConfig.GUARD_PULSE_KNOCKBACK, -to.x, -to.z);
                Vec3d c = e.getBoundingBox().getCenter();
                world.spawnParticles(Targets.dust(tint, 1.2f), c.x, c.y, c.z, 8, 0.25, 0.3, 0.25, 0);
            }
        }
    }

    /** 방패처럼 공격을 막았을 때 (믹스인에서 호출). 돔이면 공격이 들어온 쪽 표면에 파문이 인다. */
    public static void onBlocked(LivingEntity self, net.minecraft.entity.damage.DamageSource source) {
        if (!(self.getWorld() instanceof ServerWorld world)) return;
        ItemStack s = OrbitBandsItem.held(self);
        int tint = s.isEmpty() ? 0 : OrbitBandsItem.getTint(s);
        Vec3d look = self.getRotationVec(1f);
        Vec3d c = self.getPos().add(look.x * 0.8, self.getHeight() * 0.6, look.z * 0.8);
        if (tint == OrbitBandsItem.TINT_AZURE && source.getPosition() != null) {
            Vec3d n = source.getPosition().subtract(self.getPos()).normalize();
            c = self.getPos().add(n.multiply(BandsConfig.DOME_RADIUS));
            if (c.y < self.getY() + 0.3) c = new Vec3d(c.x, self.getY() + 0.3, c.z);
            float yaw = (float) (MathHelper.atan2(-n.x, n.z) * MathHelper.DEGREES_PER_RADIAN);
            float pitch = (float) (-Math.asin(MathHelper.clamp(n.y, -1, 1)) * MathHelper.DEGREES_PER_RADIAN);
            world.spawnEntity(RingPulseEntity.create(world, c.x, c.y, c.z, RingPulseEntity.DEFLECT, tint, yaw, pitch, 1.3f));
        }
        world.playSound(null, self.getX(), self.getY(), self.getZ(), ModSounds.GUARD_BLOCK, SoundCategory.PLAYERS, 1.0f, 0.9f + world.random.nextFloat() * 0.2f);
        world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 12, 0.25, 0.25, 0.25, 0.4);
        world.spawnParticles(Targets.dust(tint, 1.2f), c.x, c.y, c.z, 8, 0.3, 0.3, 0.3, 0);
    }

    /** 어느 팔이 방패 팔(=고리를 든 손)인가. */
    public static boolean isLeftArm(PlayerEntity p, Hand hand) {
        Arm arm = hand == Hand.MAIN_HAND ? p.getMainArm() : p.getMainArm().getOpposite();
        return arm == Arm.LEFT;
    }
}
