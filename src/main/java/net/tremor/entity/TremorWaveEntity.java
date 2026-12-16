package net.tremor.entity;

import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import net.tempestmaul.logic.Lightning;
import net.tremor.TremorConfig;
import net.tremor.registry.TremorEntities;
import net.tremor.registry.TremorSounds;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * 진동 충격파.
 *  BLAST : 단발. 고속으로 회전하는 압축 공기 링이 날아가며 경로의 적을 친다. 블록에 닿으면 작게 터진다
 *  MEGA  : 차징 1~3단계. 커다란 파동 벽이 전진하며 커지고, 닿은 적을 공중으로 띄워 날리고 약한 블록(유리·잎·풀)을 부순다
 *  BURST : 제자리에서 사방으로 퍼지는 링 (뽑기·공중 강타 착지 연출, 판정은 부른 쪽이 따로 한다)
 * 오버클럭이면 크기·사거리·넉백·피해가 커지고 푸른빛/금빛 이중 아크가 된다.
 */
public class TremorWaveEntity extends Entity {
    public static final byte BLAST = 0, MEGA = 1, BURST = 2;

    private static final TrackedData<Byte> KIND = DataTracker.registerData(TremorWaveEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Byte> STAGE = DataTracker.registerData(TremorWaveEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Boolean> OC = DataTracker.registerData(TremorWaveEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Vector3f> DIR = DataTracker.registerData(TremorWaveEntity.class, TrackedDataHandlerRegistry.VECTOR3F);
    private static final TrackedData<Float> SIZE = DataTracker.registerData(TremorWaveEntity.class, TrackedDataHandlerRegistry.FLOAT);

    /** 클라이언트가 채움: 처음 보일 때 화면 흔들림. */
    public static Consumer<TremorWaveEntity> CLIENT_FIRST_TICK = e -> { };

    @Nullable private UUID owner;
    private final Set<Integer> hit = new HashSet<>();
    private double traveled;

    public TremorWaveEntity(EntityType<? extends TremorWaveEntity> type, World world) {
        super(type, world);
        this.noClip = true;
    }

    private static TremorWaveEntity make(World w, byte kind, Vec3d pos, Vec3d dir, int stage, boolean oc, float size, @Nullable UUID owner) {
        TremorWaveEntity e = new TremorWaveEntity(TremorEntities.WAVE, w);
        e.setPosition(pos.x, pos.y, pos.z);
        Vec3d d = dir.lengthSquared() < 1.0E-6 ? new Vec3d(0, 0, 1) : dir.normalize();
        e.dataTracker.set(KIND, kind);
        e.dataTracker.set(STAGE, (byte) stage);
        e.dataTracker.set(OC, oc);
        e.dataTracker.set(DIR, new Vector3f((float) d.x, (float) d.y, (float) d.z));
        e.dataTracker.set(SIZE, size);
        e.owner = owner;
        return e;
    }

    public static TremorWaveEntity blast(World w, PlayerEntity p, Vec3d pos, Vec3d dir, boolean oc) {
        return make(w, BLAST, pos, dir, 0, oc, TremorConfig.BLAST_RADIUS * (float) (oc ? TremorConfig.OC_SIZE : 1), p.getUuid());
    }

    public static TremorWaveEntity mega(World w, PlayerEntity p, Vec3d pos, Vec3d dir, int stage, boolean oc) {
        return make(w, MEGA, pos, dir, stage, oc, (1.4f + stage * 0.9f) * (float) (oc ? TremorConfig.OC_SIZE : 1), p.getUuid());
    }

    public static TremorWaveEntity burst(World w, Vec3d pos, float radius, boolean oc) {
        return make(w, BURST, pos, new Vec3d(0, 1, 0), 0, oc, radius, null);
    }

    @Override
    protected void initDataTracker() {
        dataTracker.startTracking(KIND, BLAST);
        dataTracker.startTracking(STAGE, (byte) 0);
        dataTracker.startTracking(OC, false);
        dataTracker.startTracking(DIR, new Vector3f(0, 0, 1));
        dataTracker.startTracking(SIZE, 1f);
    }

    public byte getKind() { return dataTracker.get(KIND); }
    public int getStage() { return dataTracker.get(STAGE); }
    public boolean isOverclocked() { return dataTracker.get(OC); }
    public float getSize() { return dataTracker.get(SIZE); }

    public Vec3d getDir() {
        Vector3f v = dataTracker.get(DIR);
        return new Vec3d(v.x, v.y, v.z);
    }

    public int lifetime() {
        double rangeMul = isOverclocked() ? TremorConfig.OC_RANGE : 1;
        return switch (getKind()) {
            case BLAST -> (int) Math.ceil(TremorConfig.BLAST_RANGE * rangeMul / TremorConfig.BLAST_SPEED);
            case MEGA -> (int) ((12 + getStage() * 6) * rangeMul);
            default -> 12;
        };
    }

    /** MEGA 는 나아가며 커진다. */
    public float currentSize(float t) {
        if (getKind() == MEGA) return getSize() * (0.6f + 0.6f * MathHelper.clamp(t / lifetime(), 0f, 1f));
        if (getKind() == BURST) return getSize() * (1f - (1f - MathHelper.clamp(t / 10f, 0f, 1f)) * (1f - MathHelper.clamp(t / 10f, 0f, 1f)));
        return getSize();
    }

    @Override
    public void tick() {
        super.tick();
        World world = getWorld();
        if (world.isClient) {
            if (age == 1) CLIENT_FIRST_TICK.accept(this);
            return;
        }
        if (age > lifetime()) {
            discard();
            return;
        }
        if (getKind() == BURST) return;
        PlayerEntity p = owner == null ? null : world.getPlayerByUuid(owner);
        if (p == null) {
            discard();
            return;
        }
        Vec3d dir = getDir();
        double speed = getKind() == BLAST ? TremorConfig.BLAST_SPEED * (isOverclocked() ? 1.2 : 1) : TremorConfig.MEGA_SPEED;
        Vec3d from = getPos(), to = from.add(dir.multiply(speed));
        float size = currentSize(age);

        if (getKind() == BLAST) {
            BlockHitResult bh = world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this));
            hitAlong(p, from, bh.getType() == HitResult.Type.MISS ? to : bh.getPos(), size);
            if (bh.getType() != HitResult.Type.MISS) {
                Vec3d at = bh.getPos();
                ((ServerWorld) world).spawnParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0, 0, 0, 0);
                world.playSound(null, at.x, at.y, at.z, TremorSounds.PUNCH, SoundCategory.PLAYERS, 0.8f, 1.3f);
                discard();
                return;
            }
        } else {
            hitAlong(p, from, to, size);
            if (TremorConfig.BREAK_BLOCKS) breakWeak((ServerWorld) world, p, to, size);
            groundDust((ServerWorld) world, to, size);
        }
        setPosition(to);
        traveled += speed;
    }

    private void hitAlong(PlayerEntity p, Vec3d a, Vec3d b, float size) {
        World world = getWorld();
        boolean mega = getKind() == MEGA;
        int s = getStage();
        float dmgMul = isOverclocked() ? TremorConfig.OC_DAMAGE : 1f;
        double kbMul = isOverclocked() ? TremorConfig.OC_KNOCKBACK : 1;
        for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, new Box(a, b).expand(size + 1), le -> Lightning.canPush(le, p))) {
            if (hit.contains(e.getId())) continue;
            Vec3d c = e.getBoundingBox().getCenter();
            if (distToSegment(c, a, b) > size + e.getWidth() * 0.5) continue;
            hit.add(e.getId());
            Vec3d d = getDir();
            if (Lightning.canHurt(e, p)) {
                e.timeUntilRegen = 0;
                float dmg = mega ? TremorConfig.MEGA_DAMAGE_BASE + TremorConfig.MEGA_DAMAGE_PER_STAGE * (s - 1) : TremorConfig.BLAST_DAMAGE;
                e.damage(world.getDamageSources().playerAttack(p), dmg * dmgMul);
            }
            double kb = (mega ? TremorConfig.MEGA_KNOCKBACK_BASE + TremorConfig.MEGA_KNOCKBACK_PER_STAGE * (s - 1) : TremorConfig.BLAST_KNOCKBACK) * kbMul;
            e.takeKnockback(kb, -d.x, -d.z);
            e.addVelocity(0, mega ? TremorConfig.MEGA_LIFT_BASE + TremorConfig.MEGA_LIFT_PER_STAGE * (s - 1) : 0.25, 0);
            e.velocityModified = true;
            ((ServerWorld) world).spawnParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 14, 0.3, 0.4, 0.3, 0.5);
            ((ServerWorld) world).spawnParticles(ParticleTypes.SONIC_BOOM, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        }
    }

    private void breakWeak(ServerWorld w, PlayerEntity p, Vec3d center, float size) {
        int r = (int) Math.ceil(size);
        BlockPos base = BlockPos.ofFloored(center);
        for (BlockPos bp : BlockPos.iterate(base.add(-r, -r, -r), base.add(r, r, r))) {
            if (bp.getSquaredDistance(center) > size * size) continue;
            BlockState st = w.getBlockState(bp);
            if (st.isAir() || !st.getFluidState().isEmpty() || st.hasBlockEntity()) continue;
            float hard = st.getHardness(w, bp);
            if (hard < 0 || hard > TremorConfig.BREAKABLE_HARDNESS) continue;
            if (!w.canPlayerModifyAt(p, bp)) continue;
            w.breakBlock(bp, true, p);
        }
    }

    private void groundDust(ServerWorld w, Vec3d c, float size) {
        BlockPos below = BlockPos.ofFloored(c.x, c.y - size, c.z);
        for (int i = 0; i < 4 && w.getBlockState(below).isAir(); i++) below = below.down();
        BlockState g = w.getBlockState(below);
        if (g.isAir()) return;
        w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, g), c.x, below.getY() + 1.05, c.z, 10, size * 0.6, 0.1, size * 0.6, 0.2);
        w.spawnParticles(ParticleTypes.CLOUD, c.x, below.getY() + 1.1, c.z, 3, size * 0.5, 0.05, size * 0.5, 0.03);
    }

    private static double distToSegment(Vec3d p, Vec3d a, Vec3d b) {
        Vec3d ab = b.subtract(a);
        double l2 = ab.lengthSquared();
        if (l2 < 1.0E-8) return p.distanceTo(a);
        double t = MathHelper.clamp(p.subtract(a).dotProduct(ab) / l2, 0, 1);
        return p.distanceTo(a.add(ab.multiply(t)));
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 96 * 96;
    }

    @Override
    public Packet<ClientPlayPacketListener> createSpawnPacket() {
        return new EntitySpawnS2CPacket(this);
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
