package net.speedster.logic;

import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ExplosiveProjectileEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.entity.projectile.TridentEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.speedster.SpeedsterConfig;
import net.speedster.item.GogglesItem;
import net.speedster.network.SpeedsterNet;
import net.speedster.registry.SpeedsterSounds;
import net.tempestmaul.logic.Lightning;
import net.tempestmaul.logic.MaulLogic;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * 서버: 각성, 블리츠 켜기/끄기, 속도·점프·낙하 면제, 딜레이 타격 누적/폭발, 멈춘 투사체 되돌리기·회수, 사람·몹·아이템 들어 옮기기.
 * 시간 정지 자체는 ServerWorldTickMixin 이 BlitzState.frozen 을 보고 엔티티 틱을 건너뛰어 처리한다.
 */
public final class SpeedsterLogic {
    private SpeedsterLogic() {}

    private static final UUID SPEED_ID = UUID.fromString("5a1b2c3d-4e5f-4a6b-9c7d-8e9f0a1b2c3d");
    private static final DustParticleEffect SILVER = new DustParticleEffect(new Vector3f(0.82f, 0.88f, 1f), 0.9f);

    private record Stack(LivingEntity target, UUID owner, float damage, Vec3d dir, int hits) {}

    private static final Map<Integer, Stack> STACKS = new HashMap<>();
    private static final Map<UUID, Entity> CARRY = new HashMap<>();

    public static boolean isSpeedster(PlayerEntity p) {
        return p instanceof SpeedsterHolder h && h.hero$isSpeedster();
    }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(SpeedsterLogic::tick);
        AttackEntityCallback.EVENT.register(SpeedsterLogic::onAttack);
        ServerPlayerEvents.COPY_FROM.register((oldP, newP, alive) -> ((SpeedsterHolder) newP).hero$setSpeedster(isSpeedster(oldP)));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldP, newP, alive) -> {
            BlitzState.SERVER_ACTIVE.remove(newP.getUuid());
            SpeedsterNet.broadcastState(newP, isSpeedster(newP), false);
        });
        ServerPlayConnectionEvents.JOIN.register((h, s, server) -> server.execute(() -> SpeedsterNet.broadcastState(h.player, isSpeedster(h.player), false)));
        ServerPlayConnectionEvents.DISCONNECT.register((h, server) -> deactivate(h.player, false));
        EntityTrackingEvents.START_TRACKING.register((entity, viewer) -> {
            if (entity instanceof ServerPlayerEntity sp) SpeedsterNet.sendState(viewer, sp, isSpeedster(sp), BlitzState.SERVER_ACTIVE.contains(sp.getUuid()));
        });
    }

    // ───────────────────────── 각성 ─────────────────────────

    public static void awaken(ServerPlayerEntity p) {
        ((SpeedsterHolder) p).hero$setSpeedster(true);
        ServerWorld w = p.getServerWorld();
        w.playSound(null, p.getX(), p.getY(), p.getZ(), SpeedsterSounds.AWAKEN, SoundCategory.PLAYERS, 1.2f, 1f);
        w.spawnParticles(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getBodyY(0.5), p.getZ(), 60, 0.4, 0.8, 0.4, 0.35);
        w.spawnParticles(SILVER, p.getX(), p.getBodyY(0.5), p.getZ(), 30, 0.5, 0.9, 0.5, 0.05);
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 50, 2, false, false, false));
        p.sendMessage(Text.translatable("message.speedster.awaken"), false);
        SpeedsterNet.broadcastState(p, true, false);
        SpeedsterNet.fx(p, SpeedsterNet.FX_AWAKEN, p.getX(), p.getY(), p.getZ());
    }

    // ───────────────────────── 입력 ─────────────────────────

    public static void handle(ServerPlayerEntity p, int op) {
        if (!p.isAlive() || p.isSpectator() || !isSpeedster(p)) return;
        switch (op) {
            case SpeedsterNet.OP_TOGGLE -> {
                if (BlitzState.SERVER_ACTIVE.contains(p.getUuid())) deactivate(p, true);
                else activate(p);
            }
            case SpeedsterNet.OP_USE -> { if (BlitzState.SERVER_ACTIVE.contains(p.getUuid())) use(p); }
            case SpeedsterNet.OP_DEFLECT -> { if (BlitzState.SERVER_ACTIVE.contains(p.getUuid())) deflect(p); }
            default -> { }
        }
    }

    private static void activate(ServerPlayerEntity p) {
        BlitzState.SERVER_ACTIVE.add(p.getUuid());
        ServerWorld w = p.getServerWorld();
        w.playSound(null, p.getX(), p.getY(), p.getZ(), SpeedsterSounds.BLITZ_ON, SoundCategory.PLAYERS, 1.1f, 1f);
        w.spawnParticles(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getBodyY(0.5), p.getZ(), 20, 0.4, 0.7, 0.4, 0.2);
        SpeedsterNet.broadcastState(p, true, true);
        SpeedsterNet.fx(p, SpeedsterNet.FX_ON, p.getX(), p.getY(), p.getZ());
    }

    /** 끄기: 시간이 다시 흐르고, 누적된 딜레이 타격이 한꺼번에 터진다 */
    public static void deactivate(ServerPlayerEntity p, boolean announce) {
        boolean was = BlitzState.SERVER_ACTIVE.remove(p.getUuid());
        Entity carried = CARRY.remove(p.getUuid());
        if (carried != null) drop(p, carried);
        removeSpeed(p);
        p.setStepHeight(0.6f);
        releaseStacks(p);
        if (!was) return;
        if (announce) {
            ServerWorld w = p.getServerWorld();
            w.playSound(null, p.getX(), p.getY(), p.getZ(), SpeedsterSounds.BLITZ_OFF, SoundCategory.PLAYERS, 1.1f, 1f);
        }
        SpeedsterNet.broadcastState(p, isSpeedster(p), false);
        SpeedsterNet.fx(p, SpeedsterNet.FX_OFF, p.getX(), p.getY(), p.getZ());
    }

    // ───────────────────────── 딜레이 타격 ─────────────────────────

    private static ActionResult onAttack(PlayerEntity player, World world, Hand hand, Entity target, EntityHitResult hit) {
        if (world.isClient || !(player instanceof ServerPlayerEntity p) || !BlitzState.SERVER_ACTIVE.contains(p.getUuid())) return ActionResult.PASS;
        if (!(target instanceof LivingEntity le) || !Lightning.canHurt(le, p)) return ActionResult.PASS;
        float base = (float) p.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * Math.max(0.3f, p.getAttackCooldownProgress(0.5f));
        Stack s = STACKS.get(le.getId());
        Vec3d look = p.getRotationVec(1f);
        Stack n = s == null ? new Stack(le, p.getUuid(), base + SpeedsterConfig.HIT_BONUS, look, 1)
                : new Stack(le, s.owner, s.damage + base + SpeedsterConfig.HIT_BONUS, s.dir.add(look), s.hits + 1);
        STACKS.put(le.getId(), n);
        p.resetLastAttackedTicks();
        ServerWorld w = p.getServerWorld();
        w.playSound(null, le.getX(), le.getY(), le.getZ(), SpeedsterSounds.HIT_MARK, SoundCategory.PLAYERS, 0.8f, 1.0f + Math.min(1, n.hits * 0.08f));
        w.spawnParticles(SILVER, le.getX(), le.getBodyY(0.6), le.getZ(), 6, 0.3, 0.3, 0.3, 0.02);
        SpeedsterNet.mark(le, n.hits);
        return ActionResult.FAIL;
    }

    private static void releaseStacks(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        for (Iterator<Map.Entry<Integer, Stack>> it = STACKS.entrySet().iterator(); it.hasNext(); ) {
            Stack s = it.next().getValue();
            if (!s.owner.equals(p.getUuid())) continue;
            it.remove();
            LivingEntity t = s.target;
            SpeedsterNet.mark(t, 0);
            if (!t.isAlive() || t.getWorld() != w) continue;
            t.timeUntilRegen = 0;
            t.damage(w.getDamageSources().playerAttack(p), s.damage);
            Vec3d d = s.dir.lengthSquared() < 1.0E-4 ? p.getRotationVec(1f) : s.dir.normalize();
            double kb = Math.min(SpeedsterConfig.KB_MAX, SpeedsterConfig.KB_BASE + SpeedsterConfig.KB_PER_HIT * s.hits);
            t.setVelocity(d.x * kb, 0.3 + 0.06 * Math.min(10, s.hits), d.z * kb);
            t.velocityModified = true;
            w.spawnParticles(ParticleTypes.EXPLOSION, t.getX(), t.getBodyY(0.5), t.getZ(), 1, 0, 0, 0, 0);
            w.spawnParticles(SILVER, t.getX(), t.getBodyY(0.5), t.getZ(), 12 + s.hits * 3, 0.4, 0.5, 0.4, 0.2);
            w.playSound(null, t.getX(), t.getY(), t.getZ(), SpeedsterSounds.IMPACT_BURST, SoundCategory.PLAYERS, 1.1f, 1.15f - Math.min(0.4f, s.hits * 0.03f));
            SpeedsterNet.fx(p, SpeedsterNet.FX_BURST, t.getX(), t.getBodyY(0.5), t.getZ());
        }
    }

    // ───────────────────────── 투사체 / 들어 옮기기 ─────────────────────────

    private static EntityHitResult ray(ServerPlayerEntity p, java.util.function.Predicate<Entity> pred) {
        Vec3d eye = p.getEyePos(), look = p.getRotationVec(1f);
        Vec3d end = eye.add(look.multiply(SpeedsterConfig.REACH));
        Box box = p.getBoundingBox().stretch(look.multiply(SpeedsterConfig.REACH)).expand(1.0);
        EntityHitResult h = ProjectileUtil.raycast(p, eye, end, box, e -> e != p && pred.test(e), SpeedsterConfig.REACH * SpeedsterConfig.REACH);
        if (h == null) {
            h = ProjectileUtil.raycast(p, eye, end, box, e -> e != p && pred.test(e) && e.getBoundingBox().expand(0.6).raycast(eye, end).isPresent(),
                    SpeedsterConfig.REACH * SpeedsterConfig.REACH);
        }
        return h;
    }

    /** 허공 좌클릭: 멈춘 투사체를 내가 보는 방향으로 되돌린다 (시간이 흐르면 그쪽으로 날아감) */
    private static void deflect(ServerPlayerEntity p) {
        EntityHitResult h = ray(p, e -> e instanceof ProjectileEntity && e.isAlive());
        if (h == null) return;
        ProjectileEntity pr = (ProjectileEntity) h.getEntity();
        Vec3d look = p.getRotationVec(1f);
        double sp = Math.max(1.6, pr.getVelocity().length());
        pr.setVelocity(look.multiply(sp));
        pr.setOwner(p);
        pr.velocityModified = true;
        if (pr instanceof ExplosiveProjectileEntity ex) {
            ex.powerX = look.x * 0.1;
            ex.powerY = look.y * 0.1;
            ex.powerZ = look.z * 0.1;
        }
        ServerWorld w = p.getServerWorld();
        w.playSound(null, pr.getX(), pr.getY(), pr.getZ(), SpeedsterSounds.DEFLECT, SoundCategory.PLAYERS, 1f, 1.2f);
        w.spawnParticles(SILVER, pr.getX(), pr.getY(), pr.getZ(), 8, 0.15, 0.15, 0.15, 0.05);
        SpeedsterNet.fx(p, SpeedsterNet.FX_DEFLECT, pr.getX(), pr.getY(), pr.getZ());
    }

    /** 빈손 우클릭: 멈춘 투사체 회수 > 들고 있던 대상 내려놓기 > 몹·아이템 들어 올리기 */
    private static void use(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        EntityHitResult h = ray(p, e -> e instanceof ProjectileEntity && e.isAlive());
        if (h != null) {
            ProjectileEntity pr = (ProjectileEntity) h.getEntity();
            ItemStack give = ItemStack.EMPTY;
            if (pr instanceof PersistentProjectileEntity arrow && !(pr instanceof TridentEntity)
                    && arrow.pickupType != PersistentProjectileEntity.PickupPermission.DISALLOWED) give = new ItemStack(Items.ARROW);
            if (!give.isEmpty() && !p.getInventory().insertStack(give)) p.dropItem(give, false);
            w.playSound(null, pr.getX(), pr.getY(), pr.getZ(), SpeedsterSounds.CATCH, SoundCategory.PLAYERS, 1f, 1.3f);
            SpeedsterNet.fx(p, SpeedsterNet.FX_CATCH, pr.getX(), pr.getY(), pr.getZ());
            pr.discard();
            return;
        }
        Entity held = CARRY.remove(p.getUuid());
        if (held != null) {
            drop(p, held);
            return;
        }
        EntityHitResult t = ray(p, e -> (e instanceof ItemEntity && e.isAlive())
                || (e instanceof LivingEntity le && !(e instanceof PlayerEntity) && le.isAlive() && Lightning.canPush(le, p)));
        if (t == null) return;
        Entity e = t.getEntity();
        CARRY.put(p.getUuid(), e);
        BlitzState.SERVER_CARRIED.add(e.getId());
        if (e instanceof MobEntity mob) mob.getNavigation().stop();
        w.playSound(null, e.getX(), e.getY(), e.getZ(), SpeedsterSounds.CATCH, SoundCategory.PLAYERS, 0.8f, 0.9f);
        SpeedsterNet.carry(p, e, true);
        SpeedsterNet.fx(p, SpeedsterNet.FX_CARRY, e.getX(), e.getY(), e.getZ());
    }

    private static void drop(ServerPlayerEntity p, Entity e) {
        BlitzState.SERVER_CARRIED.remove(e.getId());
        if (e.isAlive()) {
            Vec3d look = p.getRotationVec(1f);
            Vec3d at = p.getPos().add(look.x * 1.2, 0.1, look.z * 1.2);
            e.refreshPositionAndAngles(at.x, at.y, at.z, e.getYaw(), e.getPitch());
            e.setVelocity(Vec3d.ZERO);
            e.velocityModified = true;
            e.fallDistance = 0;
        }
        SpeedsterNet.carry(p, e, false);
        SpeedsterNet.fx(p, SpeedsterNet.FX_DROP, e.getX(), e.getY(), e.getZ());
    }

    // ───────────────────────── 속도 ─────────────────────────

    private static double speedBonus(ServerPlayerEntity p) {
        if (GogglesItem.wearing(p)) return SpeedsterConfig.SPEED_GOGGLES;
        World w = p.getWorld();
        boolean weather = w.isRaining() && w.isSkyVisible(p.getBlockPos());
        return weather ? SpeedsterConfig.SPEED_BARE_WEATHER : SpeedsterConfig.SPEED_BARE;
    }

    private static void applySpeed(ServerPlayerEntity p) {
        EntityAttributeInstance a = p.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (a == null) return;
        double want = speedBonus(p);
        EntityAttributeModifier cur = a.getModifier(SPEED_ID);
        if (cur != null && Math.abs(cur.getValue() - want) < 1.0E-6) return;
        if (cur != null) a.removeModifier(SPEED_ID);
        a.addTemporaryModifier(new EntityAttributeModifier(SPEED_ID, "Speedster blitz", want, EntityAttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    private static void removeSpeed(ServerPlayerEntity p) {
        EntityAttributeInstance a = p.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (a != null && a.getModifier(SPEED_ID) != null) a.removeModifier(SPEED_ID);
    }

    // ───────────────────────── 매 틱 ─────────────────────────

    private static void tick(MinecraftServer server) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (!BlitzState.SERVER_ACTIVE.contains(p.getUuid())) continue;
            if (!p.isAlive() || p.isSpectator() || !isSpeedster(p)) {
                deactivate(p, false);
                continue;
            }
            applySpeed(p);
            p.setStepHeight(SpeedsterConfig.STEP_HEIGHT);
            if (p.age % 10 == 0) p.addStatusEffect(new StatusEffectInstance(StatusEffects.JUMP_BOOST, 30, SpeedsterConfig.JUMP_AMP, false, false, false));
            MaulLogic.grantSafeFall(p);
            p.fallDistance = 0;
            Entity e = CARRY.get(p.getUuid());
            if (e != null) {
                if (!e.isAlive() || e.getWorld() != p.getWorld()) {
                    CARRY.remove(p.getUuid());
                    BlitzState.SERVER_CARRIED.remove(e.getId());
                    SpeedsterNet.carry(p, e, false);
                } else {
                    // 어깨 앞에 안고 달린다
                    Vec3d look = p.getRotationVec(1f);
                    Vec3d flat = new Vec3d(look.x, 0, look.z);
                    flat = flat.lengthSquared() < 1.0E-4 ? new Vec3d(0, 0, 1) : flat.normalize();
                    Vec3d at = p.getPos().add(flat.multiply(0.75)).add(0, 0.9 - e.getHeight() * 0.35, 0);
                    e.setPosition(at.x, at.y, at.z);
                    e.setVelocity(Vec3d.ZERO);
                    e.fallDistance = 0;
                }
            }
        }
        STACKS.values().removeIf(s -> !s.target.isAlive() || server.getPlayerManager().getPlayer(s.owner) == null);
    }
}
