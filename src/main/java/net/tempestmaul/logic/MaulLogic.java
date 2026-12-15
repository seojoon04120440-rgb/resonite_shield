package net.tempestmaul.logic;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.tempestmaul.MaulConfig;
import net.tempestmaul.entity.MaulEntity;
import net.tempestmaul.entity.StormArcEntity;
import net.tempestmaul.item.TempestMaulItem;
import net.tempestmaul.network.MaulPackets;
import net.tempestmaul.registry.MaulSounds;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 폭풍추의 서버 동작: 투척·귀환·받기, 강타, 벼락 소환, 망치 끌기 비행, 공중 슬램, 낙하 피해 보호.
 */
public final class MaulLogic {
    private MaulLogic() {}

    public static final int ACTION_THUNDER = 0;
    public static final int ACTION_FLY_START = 1;
    public static final int ACTION_FLY_STOP = 2;
    public static final int ACTION_SLAM = 3;

    private static final Map<UUID, Long> FLYING = new HashMap<>();
    private static final Map<UUID, Long> SLAMMING = new HashMap<>();
    private static final Map<UUID, Long> SAFE_FALL = new HashMap<>();
    private static final Map<UUID, Long> THUNDER_READY = new HashMap<>();
    private static final Map<UUID, Long> SLAM_READY = new HashMap<>();
    /** 이번 체공 중에 쓴 비행 시간(틱). 땅·물에 닿으면 지운다. 있으면 = 이미 한 번 이륙했다 (다시 떠도 솟구침 없음). */
    private static final Map<UUID, Integer> FLY_USED = new HashMap<>();

    /** 남은 비행 시간 비율 0~1 (HUD 용, 서버 기준). */
    public static float flightLeft(PlayerEntity p) {
        Integer used = FLY_USED.get(p.getUuid());
        return used == null ? 1f : Math.max(0f, 1f - used / (float) MaulConfig.FLY_MAX_TICKS);
    }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(MaulLogic::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.player.getUuid();
            FLYING.remove(id);
            SLAMMING.remove(id);
            SAFE_FALL.remove(id);
            FLY_USED.remove(id);
        });
        AttackEntityCallback.EVENT.register(MaulLogic::onAttack);
    }

    // ───────────────────────── 공용 ─────────────────────────

    public static boolean isFlying(PlayerEntity p) {
        return FLYING.containsKey(p.getUuid());
    }

    public static boolean isSlamming(PlayerEntity p) {
        return SLAMMING.containsKey(p.getUuid());
    }

    public static void grantSafeFall(PlayerEntity p) {
        SAFE_FALL.put(p.getUuid(), p.getWorld().getTime());
    }

    /** 비행·슬램 중이거나, 그 뒤 착지 전이면 낙하 피해 없음 (믹스인에서 호출). */
    public static boolean ignoresFall(LivingEntity e) {
        if (!(e instanceof PlayerEntity p)) return false;
        UUID id = p.getUuid();
        return FLYING.containsKey(id) || SLAMMING.containsKey(id) || SAFE_FALL.containsKey(id);
    }

    /** 망치를 쥐는 손 위치 (주 손 쪽). 귀환 목표·이펙트 시작점. */
    public static Vec3d handPosition(PlayerEntity p) {
        float yaw = p.bodyYaw * MathHelper.RADIANS_PER_DEGREE;
        Vec3d fwd = new Vec3d(-MathHelper.sin(yaw), 0, MathHelper.cos(yaw));
        Vec3d right = new Vec3d(-fwd.z, 0, fwd.x);
        double side = p.getMainArm() == Arm.RIGHT ? -0.38 : 0.38;
        return p.getPos().add(0, p.getHeight() * 0.55, 0).add(right.multiply(side)).add(fwd.multiply(0.25));
    }

    private static boolean ready(ItemStack stack, PlayerEntity p) {
        return !stack.isEmpty() && !TempestMaulItem.isThrown(stack) && Worthy.canWield(p, stack);
    }

    // ───────────────────────── 투척 / 귀환 / 받기 ─────────────────────────

    public static void throwMaul(ServerPlayerEntity p, ItemStack stack, int heldTicks) {
        if (!ready(stack, p) || isSlamming(p)) return;
        ServerWorld world = p.getServerWorld();
        float power = MathHelper.clamp(heldTicks / (float) MaulConfig.THROW_FULL_CHARGE, 0.35f, 1f);
        double speed = MathHelper.lerp(power, MaulConfig.THROW_SPEED_MIN, MaulConfig.THROW_SPEED_MAX);
        Vec3d look = p.getRotationVec(1f);
        Vec3d start = p.getEyePos().add(look.multiply(0.7)).add(0, -0.55, 0);
        MaulEntity m = new MaulEntity(world, p, start, look.multiply(speed));
        world.spawnEntity(m);
        TempestMaulItem.markThrown(stack, m.getUuid(), world.getTime());
        stopFlying(p, stack);
        world.playSound(null, p.getX(), p.getY(), p.getZ(), MaulSounds.THROW, SoundCategory.PLAYERS, 1.1f, 0.85f + power * 0.25f);
        MaulPackets.broadcastAnimation(p, MaulPackets.ANIM_THROW);
    }

    public static void recall(ServerPlayerEntity p, ItemStack stack) {
        UUID id = TempestMaulItem.getEntityId(stack);
        Entity e = id == null ? null : p.getServerWorld().getEntity(id);
        if (!(e instanceof MaulEntity m) || !m.isAlive()) {
            TempestMaulItem.clearThrown(stack);
            return;
        }
        m.recall();
        MaulPackets.broadcastAnimation(p, MaulPackets.ANIM_RECALL);
    }

    /** 망치가 손에 돌아왔다. */
    public static void onCatch(PlayerEntity owner, MaulEntity m) {
        ItemStack stack = findStack(owner, m.getUuid());
        if (!stack.isEmpty()) TempestMaulItem.clearThrown(stack);
        if (owner.getWorld() instanceof ServerWorld sw) {
            Vec3d h = handPosition(owner);
            sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, h.x, h.y, h.z, 24, 0.25, 0.25, 0.25, 0.5);
            sw.playSound(null, owner.getX(), owner.getY(), owner.getZ(), MaulSounds.CATCH, SoundCategory.PLAYERS, 1.2f, 0.95f + sw.random.nextFloat() * 0.1f);
            if (owner instanceof ServerPlayerEntity sp) MaulPackets.broadcastAnimation(sp, MaulPackets.ANIM_CATCH);
        }
    }

    private static ItemStack findStack(PlayerEntity owner, UUID entityId) {
        for (int i = 0; i < owner.getInventory().size(); i++) {
            ItemStack s = owner.getInventory().getStack(i);
            if (TempestMaulItem.isMaul(s) && entityId.equals(TempestMaulItem.getEntityId(s))) return s;
        }
        return ItemStack.EMPTY;
    }

    // ───────────────────────── 근접 강타 ─────────────────────────

    /** 공격 게이지가 꽉 찬 상태로 때리면 강타: 벼락 + 충격파 + 연쇄 번개. 자격 없으면 휘두를 수 없다. */
    private static ActionResult onAttack(PlayerEntity player, net.minecraft.world.World world, Hand hand, Entity target, EntityHitResult hit) {
        if (world.isClient || !(player instanceof ServerPlayerEntity sp)) return ActionResult.PASS;
        ItemStack stack = player.getMainHandStack();
        if (!TempestMaulItem.isMaul(stack) || TempestMaulItem.isThrown(stack)) return ActionResult.PASS;
        if (!Worthy.canWield(player, stack)) {
            Worthy.reject(sp, stack);
            return ActionResult.FAIL;
        }
        if (!(target instanceof LivingEntity living) || player.getAttackCooldownProgress(0.5f) < MaulConfig.HEAVY_THRESHOLD) {
            return ActionResult.PASS;
        }
        // 바닐라 근접 피해가 먼저 들어가게, 효과는 같은 틱 뒤로 미룬다
        sp.getServer().execute(() -> heavySmash(sp, living));
        return ActionResult.PASS;
    }

    private static void heavySmash(ServerPlayerEntity p, LivingEntity target) {
        if (!target.isAlive() && target.isRemoved()) return;
        ServerWorld world = p.getServerWorld();
        Vec3d at = target.getPos();
        Vec3d look = p.getRotationVec(1f);
        target.takeKnockback(MaulConfig.HEAVY_KNOCKBACK, -look.x, -look.z);
        target.addVelocity(0, 0.3, 0);
        target.velocityModified = true;
        List<LivingEntity> hit = Lightning.strike(world, p, at, MaulConfig.HEAVY_BOLT_DAMAGE, 1.6, 0.6, 0.7f);
        Lightning.shockwave(world, p, at, MaulConfig.HEAVY_SHOCK_RADIUS, MaulConfig.HEAVY_SHOCK_DAMAGE, 0.9);
        List<LivingEntity> from = new ArrayList<>(hit);
        if (!from.contains(target)) from.add(target);
        Lightning.chainFrom(world, p, from, MaulConfig.HEAVY_CHAIN_HOPS);
        world.playSound(null, at.x, at.y, at.z, MaulSounds.SMASH, SoundCategory.PLAYERS, 1.3f, 0.9f);
        MaulPackets.broadcastAnimation(p, MaulPackets.ANIM_SMASH);
    }

    // ───────────────────────── 키 동작 ─────────────────────────

    public static void handle(ServerPlayerEntity p, int action) {
        if (!p.isAlive() || p.isSpectator()) return;
        Hand hand = TempestMaulItem.heldHand(p);
        if (hand == null) return;
        ItemStack stack = p.getStackInHand(hand);
        if (action == ACTION_FLY_STOP) {
            stopFlying(p, stack);
            return;
        }
        if (!Worthy.canWield(p, stack)) {
            Worthy.reject(p, stack);
            return;
        }
        switch (action) {
            case ACTION_THUNDER -> thunder(p, stack);
            case ACTION_FLY_START -> startFlying(p, stack);
            case ACTION_SLAM -> startSlam(p, stack);
            default -> { }
        }
    }

    /** 벼락 소환: 십자선이 가리키는 곳(적이 있으면 그 적)에 벼락 + 주변 적에게 연쇄 번개. */
    private static void thunder(ServerPlayerEntity p, ItemStack stack) {
        ServerWorld world = p.getServerWorld();
        long now = world.getTime();
        Long ready = THUNDER_READY.get(p.getUuid());
        if (ready != null && now < ready) {
            p.sendMessage(Text.translatable("message.tempest_maul.thunder_cooldown", (int) Math.ceil((ready - now) / 20.0)), true);
            return;
        }
        THUNDER_READY.put(p.getUuid(), now + MaulConfig.THUNDER_COOLDOWN);

        Vec3d eye = p.getEyePos();
        Vec3d look = p.getRotationVec(1f);
        Vec3d far = eye.add(look.multiply(MaulConfig.THUNDER_RANGE));
        BlockHitResult block = world.raycast(new RaycastContext(eye, far, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.ANY, p));
        Vec3d end = block.getType() == HitResult.Type.MISS ? far : block.getPos();
        EntityHitResult eh = ProjectileUtil.raycast(p, eye, end, p.getBoundingBox().stretch(end.subtract(eye)).expand(1.5),
                e -> e instanceof LivingEntity le && Lightning.canHurt(le, p), end.squaredDistanceTo(eye));
        Vec3d target;
        if (eh != null) {
            target = eh.getEntity().getPos();
        } else {
            // 허공을 가리켰으면 그 아래 땅으로
            BlockHitResult down = world.raycast(new RaycastContext(end, end.add(0, -40, 0), RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.ANY, p));
            target = down.getType() == HitResult.Type.MISS ? end : down.getPos();
        }
        // 망치를 치켜든 손에서 하늘로 솟는 번개 (부르는 연출)
        Vec3d h = handPosition(p).add(0, 0.9, 0);
        world.spawnEntity(StormArcEntity.arc(world, h, h.add(0, 9, 0), 1.2f));
        List<LivingEntity> hit = Lightning.strike(world, p, target, MaulConfig.BOLT_DAMAGE, MaulConfig.BOLT_RADIUS, MaulConfig.BOLT_KNOCKBACK, 1.4f);
        Lightning.chainFrom(world, p, hit, MaulConfig.CHAIN_HOPS);
        if (hit.isEmpty()) {
            java.util.Set<Integer> none = new java.util.HashSet<>();
            Lightning.chain(world, p, target.add(0, 1, 0), none, MaulConfig.CHAIN_HOPS, MaulConfig.CHAIN_DAMAGE);
        }
        MaulPackets.broadcastAnimation(p, MaulPackets.ANIM_SUMMON);
    }

    // ───────────────────────── 망치 끌기 비행 ─────────────────────────

    private static void startFlying(ServerPlayerEntity p, ItemStack stack) {
        if (isFlying(p) || isSlamming(p) || TempestMaulItem.isThrown(stack)) return;
        if (p.hasVehicle() || p.isFallFlying() || p.getAbilities().flying || p.isTouchingWater()) return;
        Integer used = FLY_USED.get(p.getUuid());
        if (used != null && used >= MaulConfig.FLY_MAX_TICKS) {
            p.sendMessage(Text.translatable("message.tempest_maul.fly_empty"), true);
            return;
        }
        boolean firstTakeoff = used == null;
        FLY_USED.put(p.getUuid(), used == null ? 0 : used);
        long now = p.getWorld().getTime();
        FLYING.put(p.getUuid(), now);
        TempestMaulItem.setFlying(stack, true);
        Vec3d look = p.getRotationVec(1f);
        Vec3d v = p.getVelocity();
        // 솟구침은 체공마다 처음 한 번만 (점프 연타로 계속 솟아오르는 것을 막는다)
        double up = firstTakeoff ? Math.max(v.y, 0) + MaulConfig.FLY_START_BOOST : v.y;
        p.setVelocity(v.x * 0.5 + look.x * 0.6, up, v.z * 0.5 + look.z * 0.6);
        p.velocityModified = true;
        p.fallDistance = 0f;
        ServerWorld world = p.getServerWorld();
        world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY(), p.getZ(), 30, 0.4, 0.2, 0.4, 0.5);
        world.spawnParticles(ParticleTypes.CLOUD, p.getX(), p.getY(), p.getZ(), 10, 0.3, 0.1, 0.3, 0.05);
        world.playSound(null, p.getX(), p.getY(), p.getZ(), MaulSounds.FLY_START, SoundCategory.PLAYERS, 1.1f, 1.0f);
        MaulPackets.broadcastAnimation(p, MaulPackets.ANIM_FLY_START);
    }

    private static void stopFlying(PlayerEntity p, ItemStack stack) {
        if (FLYING.remove(p.getUuid()) != null) grantSafeFall(p);
        if (!stack.isEmpty()) TempestMaulItem.setFlying(stack, false);
    }

    private static void tickFlying(ServerPlayerEntity p, ItemStack stack, long start) {
        ServerWorld world = p.getServerWorld();
        long t = world.getTime() - start;
        if (stack.isEmpty() || TempestMaulItem.isThrown(stack) || p.hasVehicle() || p.isTouchingWater() || p.isFallFlying()
                || (p.isOnGround() && t > 6)) {
            stopFlying(p, stack);
            return;
        }
        int used = FLY_USED.merge(p.getUuid(), 1, Integer::sum);
        if (used >= MaulConfig.FLY_MAX_TICKS) {
            stopFlying(p, stack);
            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY() + 1, p.getZ(), 20, 0.4, 0.5, 0.4, 0.3);
            world.playSound(null, p.getX(), p.getY(), p.getZ(), MaulSounds.FLY_LOOP, SoundCategory.PLAYERS, 0.8f, 0.6f);
            p.sendMessage(Text.translatable("message.tempest_maul.fly_empty"), true);
            return;
        }
        Vec3d look = p.getRotationVec(1f);
        Vec3d want = look.multiply(MaulConfig.FLY_SPEED);
        Vec3d v = p.getVelocity();
        Vec3d nv = v.add(want.subtract(v).multiply(MaulConfig.FLY_RESPONSE)).add(0, 0.08, 0); // 중력 상쇄
        p.setVelocity(nv);
        p.velocityModified = true;
        p.fallDistance = 0f;
        Vec3d h = handPosition(p).add(look.multiply(0.6)).add(0, 0.5, 0);
        if (t % 4 == 0) world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, h.x, h.y, h.z, 3, 0.15, 0.15, 0.15, 0.2);
        if (t % 6 == 0) world.spawnParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.5, p.getZ(), 1, 0.2, 0.2, 0.2, 0.01);
        if (t % MaulConfig.FLY_SOUND_INTERVAL == 0) {
            world.playSound(null, p.getX(), p.getY(), p.getZ(), MaulSounds.FLY_LOOP, SoundCategory.PLAYERS, 0.8f, 0.9f + world.random.nextFloat() * 0.2f);
        }
    }

    // ───────────────────────── 공중 슬램 ─────────────────────────

    private static void startSlam(ServerPlayerEntity p, ItemStack stack) {
        if (isSlamming(p) || TempestMaulItem.isThrown(stack)) return;
        if (p.isOnGround() || p.hasVehicle() || p.isTouchingWater() || p.getAbilities().flying) return;
        ServerWorld world = p.getServerWorld();
        long now = world.getTime();
        Long ready = SLAM_READY.get(p.getUuid());
        if (ready != null && now < ready) return;
        SLAM_READY.put(p.getUuid(), now + MaulConfig.SLAM_COOLDOWN);
        stopFlying(p, stack);
        SLAMMING.put(p.getUuid(), now);
        grantSafeFall(p);
        Vec3d look = p.getRotationVec(1f);
        p.setVelocity(look.x * 0.35, -MaulConfig.SLAM_DIVE_SPEED, look.z * 0.35);
        p.velocityModified = true;
        p.fallDistance = 0f;
        world.playSound(null, p.getX(), p.getY(), p.getZ(), MaulSounds.FLY_START, SoundCategory.PLAYERS, 1.0f, 0.6f);
        MaulPackets.broadcastAnimation(p, MaulPackets.ANIM_SLAM);
    }

    private static void tickSlam(ServerPlayerEntity p, ItemStack stack, long start) {
        ServerWorld world = p.getServerWorld();
        long t = world.getTime() - start;
        p.fallDistance = 0f;
        if (stack.isEmpty()) {
            SLAMMING.remove(p.getUuid());
            grantSafeFall(p);
            return;
        }
        if (p.isOnGround() || p.isTouchingWater() || p.isClimbing() || t > MaulConfig.SLAM_MAX_TICKS) {
            slamImpact(p);
            return;
        }
        Vec3d v = p.getVelocity();
        p.setVelocity(v.x * 0.92, -MaulConfig.SLAM_DIVE_SPEED, v.z * 0.92);
        p.velocityModified = true;
        Vec3d h = p.getPos();
        if (t % 2 == 0) world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, h.x, h.y, h.z, 3, 0.25, 0.4, 0.25, 0.15);
    }

    private static void slamImpact(ServerPlayerEntity p) {
        ServerWorld world = p.getServerWorld();
        SLAMMING.remove(p.getUuid());
        grantSafeFall(p);
        p.fallDistance = 0f;
        p.setVelocity(0, 0.05, 0);
        p.velocityModified = true;
        Vec3d c = p.getPos();
        double r = MaulConfig.SLAM_RADIUS;

        // 광역 충격파 + 강한 넉백
        List<LivingEntity> hit = new ArrayList<>();
        for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(r, 3.0, r), le -> Lightning.canPush(le, p))) {
            Vec3d to = e.getPos().subtract(c);
            double d = Math.sqrt(to.x * to.x + to.z * to.z);
            if (d > r) continue;
            Vec3d out = d < 0.3 ? p.getRotationVec(1f) : new Vec3d(to.x / d, 0, to.z / d);
            float falloff = (float) (1.0 - 0.55 * d / r);
            if (Lightning.canHurt(e, p)) {
                e.timeUntilRegen = 0;
                e.damage(world.getDamageSources().playerAttack(p), MaulConfig.SLAM_DAMAGE * falloff);
                hit.add(e);
            }
            e.takeKnockback(MaulConfig.SLAM_KNOCKBACK * falloff, -out.x, -out.z);
            e.addVelocity(0, 0.7 * falloff, 0);
            e.velocityModified = true;
        }
        // 착지점과 둘레에 벼락 여러 줄기
        Lightning.strike(world, p, c, 0f, 1.5, 0.3, 1.5f);
        for (int i = 0; i < MaulConfig.SLAM_BOLTS; i++) {
            double a = Math.PI * 2 * i / MaulConfig.SLAM_BOLTS + world.random.nextDouble() * 0.6;
            double rr = r * (0.45 + world.random.nextDouble() * 0.4);
            Vec3d at = c.add(Math.cos(a) * rr, 0, Math.sin(a) * rr);
            BlockHitResult down = world.raycast(new RaycastContext(at.add(0, 3, 0), at.add(0, -6, 0), RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.ANY, p));
            if (down.getType() != HitResult.Type.MISS) at = down.getPos();
            Lightning.visualBolt(world, at, 0.9f);
        }
        Lightning.chainFrom(world, p, hit, 2);

        // 폭발·흙먼지·스파크 (블록은 부수지 않는다)
        world.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y + 0.3, c.z, 1, 0, 0, 0, 0);
        world.spawnParticles(ParticleTypes.FLASH, c.x, c.y + 0.5, c.z, 1, 0, 0, 0, 0);
        BlockState ground = world.getBlockState(BlockPos.ofFloored(c.x, c.y - 0.2, c.z));
        for (int i = 0; i < 40; i++) {
            double a = Math.PI * 2 * i / 40;
            double rr = 0.7 + world.random.nextDouble() * r * 0.6;
            double x = c.x + Math.cos(a) * rr, z = c.z + Math.sin(a) * rr;
            if (!ground.isAir()) {
                world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, ground), x, c.y + 0.1, z, 3,
                        Math.cos(a) * 0.3, 0.4, Math.sin(a) * 0.3, 0.3);
            }
            world.spawnParticles(ParticleTypes.CLOUD, x, c.y + 0.2, z, 0, Math.cos(a) * 0.6, 0.06, Math.sin(a) * 0.6, 1.0);
            if (i % 2 == 0) world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, x, c.y + 0.3, z, 3, 0.1, 0.3, 0.1, 0.6);
        }
        world.spawnEntity(net.orbitbands.entity.RingPulseEntity.create(world, c.x, c.y + 0.08, c.z,
                net.orbitbands.entity.RingPulseEntity.SLAM, net.orbitbands.item.OrbitBandsItem.TINT_AZURE, 0f, -90f, (float) r));
        world.playSound(null, c.x, c.y, c.z, MaulSounds.SLAM, SoundCategory.PLAYERS, 2.0f, 1.0f);
        MaulPackets.broadcastAnimation(p, MaulPackets.ANIM_SLAM_LAND);
    }

    // ───────────────────────── 매 틱 ─────────────────────────

    private static void tick(MinecraftServer server) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            UUID id = p.getUuid();
            ItemStack stack = TempestMaulItem.held(p);
            Long fly = FLYING.get(id);
            if (fly != null) tickFlying(p, stack, fly);
            Long slam = SLAMMING.get(id);
            if (slam != null) tickSlam(p, stack, slam);
            if ((p.isOnGround() || p.isTouchingWater() || p.isClimbing()) && !FLYING.containsKey(id)) FLY_USED.remove(id);
            if (p.isOnGround() || p.isTouchingWater() || p.isClimbing()) {
                Long since = SAFE_FALL.get(id);
                if (since != null && p.getWorld().getTime() - since >= 5 && !FLYING.containsKey(id) && !SLAMMING.containsKey(id)) {
                    SAFE_FALL.remove(id);
                }
            }
            if (!p.isOnGround() && ignoresFall(p)) p.fallDistance = 0f;
        }
    }
}
