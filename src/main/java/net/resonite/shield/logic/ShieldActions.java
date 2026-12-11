package net.resonite.shield.logic;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.resonite.shield.ShieldConfig;
import net.resonite.shield.entity.ResoniteShieldEntity;
import net.resonite.shield.item.ResoniteShieldItem;
import net.resonite.shield.network.ModPackets;
import net.resonite.shield.registry.ModItems;
import net.resonite.shield.registry.ModSounds;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 서버에서 실행되는 방패 동작: 투척, 귀환 호출, 캐치, 쉴드 배시, 착지 충격, 방어 반발. */
public final class ShieldActions {
    private ShieldActions() {}

    public static final int ACTION_THROW_OR_RECALL = 0;
    public static final int ACTION_BASH = 1;

    private static final Map<UUID, Long> LAST_BASH = new HashMap<>();
    private static final Vector3f CYAN = new Vector3f(0.35f, 0.85f, 1.0f);

    public static void handle(ServerPlayerEntity player, int action) {
        if (!player.isAlive() || player.isSpectator()) return;
        switch (action) {
            case ACTION_THROW_OR_RECALL -> throwOrRecall(player);
            case ACTION_BASH -> bash(player);
            default -> { }
        }
    }

    // ───────────────────────── 찾기 ─────────────────────────

    /** 방패를 든 손: 방어 중인 손 → 주 손 → 보조 손. */
    @Nullable
    public static Hand findShieldHand(PlayerEntity player) {
        if (player.isUsingItem() && player.getActiveItem().isOf(ModItems.RESONITE_SHIELD)) return player.getActiveHand();
        if (player.getMainHandStack().isOf(ModItems.RESONITE_SHIELD)) return Hand.MAIN_HAND;
        if (player.getOffHandStack().isOf(ModItems.RESONITE_SHIELD)) return Hand.OFF_HAND;
        return null;
    }

    public static boolean isLeftArm(PlayerEntity player, Hand hand) {
        Arm arm = hand == Hand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        return arm == Arm.LEFT;
    }

    @Nullable
    public static ItemStack findThrownStack(PlayerEntity player, UUID shieldId) {
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = inv.getStack(i);
            if (s.isOf(ModItems.RESONITE_SHIELD) && ResoniteShieldItem.isThrown(s) && shieldId.equals(ResoniteShieldItem.getShieldId(s))) {
                return s;
            }
        }
        return null;
    }

    @Nullable
    private static ResoniteShieldEntity findFlyingShield(ServerPlayerEntity player) {
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = inv.getStack(i);
            if (!s.isOf(ModItems.RESONITE_SHIELD) || !ResoniteShieldItem.isThrown(s)) continue;
            UUID id = ResoniteShieldItem.getShieldId(s);
            Entity e = id == null ? null : player.getServerWorld().getEntity(id);
            if (e instanceof ResoniteShieldEntity shield && shield.isAlive() && shield.getOwner() == player) return shield;
        }
        return null;
    }

    // ───────────────────────── 투척 / 귀환 ─────────────────────────

    private static void throwOrRecall(ServerPlayerEntity player) {
        ResoniteShieldEntity flying = findFlyingShield(player);
        if (flying != null) {
            if (!flying.isReturning()) {
                flying.startReturn();
                Hand hand = findShieldHand(player);
                ModPackets.broadcastAnimation(player, ModPackets.ANIM_RECALL, hand != null && isLeftArm(player, hand));
            }
            return;
        }

        Hand hand = findShieldHand(player);
        if (hand == null) return;
        ItemStack stack = player.getStackInHand(hand);
        if (ResoniteShieldItem.isThrown(stack)) return; // 엔티티를 잃은 상태: inventoryTick 이 곧 복구한다
        if (player.getItemCooldownManager().isCoolingDown(ModItems.RESONITE_SHIELD)) return;

        ServerWorld world = player.getServerWorld();
        ResoniteShieldEntity shield = new ResoniteShieldEntity(world, player, stack);
        Vec3d look = player.getRotationVec(1.0f);
        Vec3d side = new Vec3d(-look.z, 0, look.x).normalize().multiply(isLeftArm(player, hand) ? -0.25 : 0.25);
        Vec3d start = player.getEyePos().add(0, -0.35, 0).add(look.multiply(0.7)).add(side);
        shield.setPosition(start.x, start.y - ResoniteShieldEntity.CENTER_Y, start.z);
        shield.setVelocity(look.multiply(ShieldConfig.THROW_SPEED));
        world.spawnEntity(shield);

        ResoniteShieldItem.markThrown(stack, shield.getUuid(), world.getTime());
        player.getItemCooldownManager().set(ModItems.RESONITE_SHIELD, ShieldConfig.THROW_COOLDOWN);
        player.getInventory().markDirty();

        world.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.SHIELD_THROW,
                SoundCategory.PLAYERS, 1.0f, 0.95f + world.random.nextFloat() * 0.1f);
        ModPackets.broadcastAnimation(player, ModPackets.ANIM_THROW, isLeftArm(player, hand));
    }

    /** 엔티티가 시전자에게 닿았을 때. 방패 표시를 지우고, 우클릭을 누르고 있었다면 바로 방어 상태로 이어진다. */
    public static void catchShield(PlayerEntity owner, ResoniteShieldEntity shield) {
        ItemStack stack = findThrownStack(owner, shield.getUuid());
        if (stack == null) return; // 방패를 상자에 넣었거나 버렸다 → 아무것도 만들지 않음 (복제 방지)

        ResoniteShieldItem.clearThrown(stack);
        owner.getInventory().markDirty();

        boolean perfect = owner.isUsingItem() && owner.getActiveItem() == stack;
        ServerWorld world = (ServerWorld) owner.getWorld();
        Vec3d c = owner.getPos().add(0, owner.getHeight() * 0.62, 0);
        if (perfect) {
            // 노딜레이 방어 캐치: 이미 우클릭 중이므로 isBlocking() 이 이 틱부터 참 (LivingEntityMixin 참고)
            world.playSound(null, owner.getX(), owner.getY(), owner.getZ(), ModSounds.SHIELD_PERFECT_CATCH,
                    SoundCategory.PLAYERS, 1.1f, 1.0f);
            world.spawnParticles(new DustParticleEffect(CYAN, 1.6f), c.x, c.y, c.z, 20, 0.45, 0.45, 0.45, 0.0);
            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 24, 0.4, 0.4, 0.4, 0.6);
        } else {
            world.playSound(null, owner.getX(), owner.getY(), owner.getZ(), ModSounds.SHIELD_CATCH,
                    SoundCategory.PLAYERS, 0.9f, 1.0f);
            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 10, 0.3, 0.3, 0.3, 0.3);
        }

        if (owner instanceof ServerPlayerEntity sp) {
            Hand hand = owner.getMainHandStack() == stack ? Hand.MAIN_HAND
                    : owner.getOffHandStack() == stack ? Hand.OFF_HAND : null;
            if (hand != null) {
                ModPackets.broadcastAnimation(sp, perfect ? ModPackets.ANIM_PERFECT_CATCH : ModPackets.ANIM_CATCH, isLeftArm(owner, hand));
            }
        }
    }

    // ───────────────────────── 쉴드 배시 ─────────────────────────

    private static void bash(ServerPlayerEntity player) {
        if (!ResoniteShieldItem.isGuarding(player)) return;
        ServerWorld world = player.getServerWorld();
        long now = world.getTime();
        Long last = LAST_BASH.get(player.getUuid());
        if (last != null && now - last < ShieldConfig.BASH_COOLDOWN && now >= last) return;
        LAST_BASH.put(player.getUuid(), now);

        Vec3d look = player.getRotationVec(1.0f);
        Vec3d flat = new Vec3d(look.x, 0, look.z);
        flat = flat.lengthSquared() < 1.0E-4 ? new Vec3d(0, 0, 1) : flat.normalize();
        Vec3d origin = player.getPos().add(0, player.getHeight() * 0.5, 0);

        Box area = player.getBoundingBox().stretch(look.multiply(ShieldConfig.BASH_RANGE)).expand(1.0, 0.6, 1.0);
        List<Entity> found = world.getOtherEntities(player, area, e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator());
        int hits = 0;
        for (Entity e : found) {
            LivingEntity target = (LivingEntity) e;
            Vec3d to = target.getBoundingBox().getCenter().subtract(origin);
            double dist = to.length();
            if (dist > ShieldConfig.BASH_RANGE + target.getWidth() * 0.5) continue;
            if (dist > 0.5 && to.normalize().dotProduct(look) < ShieldConfig.BASH_CONE_COS) continue;
            if (target instanceof PlayerEntity other && !player.shouldDamagePlayer(other)) continue;
            if (target instanceof TameableEntity tame && tame.isOwner(player)) continue;

            target.timeUntilRegen = 0;
            target.damage(player.getDamageSources().playerAttack(player), ShieldConfig.BASH_DAMAGE);
            target.takeKnockback(ShieldConfig.BASH_KNOCKBACK, -flat.x, -flat.z);
            target.addVelocity(0, 0.18, 0);
            target.velocityModified = true;
            stun(target);

            Vec3d c = target.getBoundingBox().getCenter();
            world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 16, 0.3, 0.3, 0.3, 0.45);
            world.spawnParticles(new DustParticleEffect(CYAN, 1.4f), c.x, c.y, c.z, 10, 0.3, 0.4, 0.3, 0.0);
            hits++;
        }

        // 몸을 살짝 앞으로 내밀며 밀친다
        player.addVelocity(flat.x * 0.32, 0.0, flat.z * 0.32);
        player.velocityModified = true;

        Vec3d front = origin.add(flat.multiply(1.1));
        world.spawnParticles(ParticleTypes.SWEEP_ATTACK, front.x, front.y, front.z, 1, 0, 0, 0, 0);
        world.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.SHIELD_BASH,
                SoundCategory.PLAYERS, hits > 0 ? 1.1f : 0.7f, hits > 0 ? 1.0f : 1.25f);

        Hand hand = player.getActiveHand();
        ModPackets.broadcastAnimation(player, ModPackets.ANIM_BASH, isLeftArm(player, hand));
    }

    /** 짧은 경직: 이동을 멈추고(구속 VII) 공격력을 깎는다. 길 찾기도 끊는다. */
    public static void stun(LivingEntity target) {
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, ShieldConfig.BASH_STUN_TICKS, 6, false, false, true));
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, ShieldConfig.BASH_STUN_TICKS, 2, false, false, true));
        if (target instanceof MobEntity mob) {
            mob.getNavigation().stop();
            mob.setAttacking(false);
        }
    }

    // ───────────────────────── 방어 관련 훅 (믹스인에서 호출) ─────────────────────────

    /** 방어 자세로 떨어졌을 때: 착지 충격파. */
    public static void onShieldLanding(LivingEntity self, float fallDistance) {
        if (!(self.getWorld() instanceof ServerWorld world)) return;
        world.playSound(null, self.getX(), self.getY(), self.getZ(), ModSounds.SHIELD_LAND,
                SoundCategory.PLAYERS, MathHelper.clamp(fallDistance / 10f, 0.5f, 1.4f), 1.0f);
        world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, self.getX(), self.getY() + 0.1, self.getZ(), 30, 1.0, 0.1, 1.0, 0.4);
        world.spawnParticles(new DustParticleEffect(CYAN, 1.8f), self.getX(), self.getY() + 0.15, self.getZ(), 24, 1.2, 0.05, 1.2, 0.0);
        world.spawnParticles(ParticleTypes.CLOUD, self.getX(), self.getY() + 0.1, self.getZ(), 16, 0.9, 0.05, 0.9, 0.05);

        if (fallDistance < ShieldConfig.LANDING_SHOCK_MIN_FALL || !(self instanceof PlayerEntity player)) return;
        float damage = Math.min(fallDistance * 0.6f, 12.0f);
        Box area = self.getBoundingBox().expand(ShieldConfig.LANDING_SHOCK_RADIUS, 1.0, ShieldConfig.LANDING_SHOCK_RADIUS);
        for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, area, t -> t != self && t.isAlive())) {
            if (!ResoniteShieldEntity.isEnemyOf(e, player)) continue;
            Vec3d away = e.getPos().subtract(self.getPos());
            away = away.lengthSquared() < 1.0E-4 ? new Vec3d(1, 0, 0) : away.normalize();
            e.damage(self.getDamageSources().playerAttack(player), damage);
            e.takeKnockback(1.0, -away.x, -away.z);
            e.addVelocity(0, 0.3, 0);
            e.velocityModified = true;
        }
    }

    /** 공격을 막았을 때: 공명 소리 + 근접 공격자를 살짝 밀어낸다. */
    public static void onBlocked(LivingEntity self, @Nullable Entity attacker, boolean projectile) {
        if (!(self.getWorld() instanceof ServerWorld world)) return;
        Vec3d look = self.getRotationVec(1.0f);
        Vec3d c = self.getPos().add(look.x * 0.6, self.getHeight() * 0.6, look.z * 0.6);
        world.playSound(null, self.getX(), self.getY(), self.getZ(), ModSounds.SHIELD_BLOCK,
                SoundCategory.PLAYERS, 1.0f, 0.9f + world.random.nextFloat() * 0.2f);
        world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 12, 0.25, 0.25, 0.25, 0.4);
        world.spawnParticles(new DustParticleEffect(CYAN, 1.2f), c.x, c.y, c.z, 6, 0.25, 0.25, 0.25, 0.0);

        if (!projectile && attacker instanceof LivingEntity living && living.squaredDistanceTo(self) < 16.0) {
            Vec3d away = living.getPos().subtract(self.getPos());
            if (away.lengthSquared() > 1.0E-4) {
                away = away.normalize();
                living.takeKnockback(ShieldConfig.BLOCK_REPEL, -away.x, -away.z);
            }
        }
    }
}
