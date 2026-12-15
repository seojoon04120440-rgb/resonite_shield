package net.gatering.entity;

import net.gatering.GateConfig;
import net.gatering.logic.GateLogic;
import net.gatering.registry.GateEntities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * 포털 하나. 엔티티 위치 = 원판 중심, NORMAL = 앞면 방향.
 *  PAIR        : 전투 포털 (우클릭). 두 개면 서로, 세 개 이상이면 릴레이 P1→P2→…→Pn→P1
 *  CUT         : 포털 깎기 (좌클릭). 열렸다 곧바로 닫히며 경계면의 적을 벤다
 *  SHUTTER     : 카운터 셔터 (K). 눈앞의 방어 포털 → SHUTTER_EXIT (대상 뒤편)
 *  STEP        : 스텝 워프 연출용 (판정 없음)
 *  GATE        : 웨이포인트 관문. 지나가면 저장한 장소(다른 차원 포함)로
 *  GATE_EXIT   : 도착지에 잠깐 열리는 출구 연출
 * 판정: 매 틱 주변 엔티티의 "중심이 원판 면을 건넜는지"를 직전 틱 위치와 비교해 본다 (빠른 화살도 놓치지 않음).
 */
public class PortalEntity extends Entity {
    public static final byte PAIR = 0, CUT = 1, SHUTTER = 2, SHUTTER_EXIT = 3, STEP = 4, GATE = 5, GATE_EXIT = 6;

    private static final TrackedData<Byte> KIND = DataTracker.registerData(PortalEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Vector3f> NORMAL = DataTracker.registerData(PortalEntity.class, TrackedDataHandlerRegistry.VECTOR3F);
    private static final TrackedData<Float> RADIUS = DataTracker.registerData(PortalEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Integer> LIFE = DataTracker.registerData(PortalEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> CLOSE_AGE = DataTracker.registerData(PortalEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Byte> INDEX = DataTracker.registerData(PortalEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Boolean> LINKED = DataTracker.registerData(PortalEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    // 서버 전용
    @Nullable public UUID owner;
    @Nullable public PortalEntity partner;
    @Nullable public RegistryKey<World> destWorld;
    @Nullable public Vec3d destPos;
    public float destYaw, destPitch;
    /** 카운터 셔터가 노린 적 (투사체를 그쪽으로 다시 겨눈다) */
    @Nullable public net.minecraft.entity.LivingEntity shutterTarget;
    private boolean guillotineOnClose = true;
    private final Map<Integer, Vec3d> lastCenters = new HashMap<>();

    public PortalEntity(EntityType<? extends PortalEntity> type, World world) {
        super(type, world);
        this.noClip = true;
    }

    public static PortalEntity create(World world, byte kind, Vec3d center, Vec3d normal, float radius, int life, @Nullable UUID owner) {
        PortalEntity p = new PortalEntity(GateEntities.PORTAL, world);
        p.setPosition(center.x, center.y, center.z);
        p.dataTracker.set(KIND, kind);
        Vec3d n = normal.normalize();
        p.dataTracker.set(NORMAL, new Vector3f((float) n.x, (float) n.y, (float) n.z));
        p.dataTracker.set(RADIUS, radius);
        p.dataTracker.set(LIFE, life);
        p.owner = owner;
        p.guillotineOnClose = kind == PAIR || kind == CUT;
        return p;
    }

    @Override
    protected void initDataTracker() {
        dataTracker.startTracking(KIND, PAIR);
        dataTracker.startTracking(NORMAL, new Vector3f(0, 0, 1));
        dataTracker.startTracking(RADIUS, 1f);
        dataTracker.startTracking(LIFE, 200);
        dataTracker.startTracking(CLOSE_AGE, -1);
        dataTracker.startTracking(INDEX, (byte) 0);
        dataTracker.startTracking(LINKED, false);
    }

    public byte getKind() { return dataTracker.get(KIND); }
    public float getRadius() { return dataTracker.get(RADIUS); }
    public int getLife() { return dataTracker.get(LIFE); }
    public int getCloseAge() { return dataTracker.get(CLOSE_AGE); }
    public int getIndex() { return dataTracker.get(INDEX); }
    public boolean isLinked() { return dataTracker.get(LINKED); }
    public void setIndex(int i) { dataTracker.set(INDEX, (byte) i); }
    public void setLinked(boolean v) { dataTracker.set(LINKED, v); }
    public void setGuillotine(boolean v) { guillotineOnClose = v; }

    public Vec3d getNormal() {
        Vector3f v = dataTracker.get(NORMAL);
        return new Vec3d(v.x, v.y, v.z);
    }

    /** 원판의 오른쪽·위 방향 (서버·클라이언트가 같은 규칙으로 계산). */
    public static Vec3d[] basis(Vec3d n) {
        Vec3d ref = Math.abs(n.y) < 0.95 ? new Vec3d(0, 1, 0) : new Vec3d(0, 0, 1);
        Vec3d right = ref.crossProduct(n).normalize();
        Vec3d up = n.crossProduct(right).normalize();
        return new Vec3d[]{right, up};
    }

    public boolean isClosing() {
        return getCloseAge() >= 0;
    }

    /** 열림 정도 0~1 (불꽃으로 원을 깎아 나가는 진행). */
    public float openProgress(float td) {
        int openTicks = getKind() == CUT ? 3 : GateConfig.OPEN_TICKS;
        return MathHelper.clamp((age + td) / openTicks, 0f, 1f);
    }

    public boolean isOpen() {
        return age >= (getKind() == CUT ? 3 : GateConfig.OPEN_TICKS) && !isClosing();
    }

    /** 닫기 시작. 절단 판정은 닫히기 시작하는 순간에 한 번. */
    public void beginClose() {
        if (isClosing() || getWorld().isClient) return;
        dataTracker.set(CLOSE_AGE, age);
        GateLogic.onPortalClosing(this, guillotineOnClose);
    }

    @Override
    public void tick() {
        super.tick();
        World world = getWorld();
        Vec3d c = getPos();
        Vec3d n = getNormal();
        if (world.isClient) {
            // 가장자리에서 튀는 금빛 불티 (진짜 파티클, 몇 개만)
            if (!isClosing() && random.nextFloat() < 0.6f) {
                Vec3d[] b = basis(n);
                double a = random.nextDouble() * Math.PI * 2;
                float r = getRadius() * openProgress(0);
                Vec3d p = c.add(b[0].multiply(Math.cos(a) * r)).add(b[1].multiply(Math.sin(a) * r));
                Vec3d tan = b[0].multiply(-Math.sin(a)).add(b[1].multiply(Math.cos(a))).multiply(0.12);
                world.addParticle(random.nextBoolean() ? ParticleTypes.SMALL_FLAME : ParticleTypes.WAX_OFF,
                        p.x, p.y, p.z, tan.x, tan.y - 0.02, tan.z);
            }
            return;
        }
        if (isClosing()) {
            if (age - getCloseAge() >= GateConfig.CLOSE_TICKS) discard();
            return;
        }
        if (age >= getLife()) {
            beginClose();
            return;
        }
        if (partner != null && (partner.isRemoved() || partner.isClosing())) {
            partner = null;
            setLinked(false);
        }
        if (!isOpen()) return;
        boolean teleports = (getKind() == PAIR || getKind() == SHUTTER) && partner != null || getKind() == GATE && destPos != null;
        if (!teleports) return;

        double r = getRadius();
        Box box = new Box(c, c).expand(r + 3.5);
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (Entity e : world.getOtherEntities(this, box, e -> !(e instanceof PortalEntity) && !e.isSpectator()
                && !e.hasVehicle() && !e.hasPassengers())) {
            seen.add(e.getId());
            Vec3d now = e.getBoundingBox().getCenter();
            Vec3d prev = lastCenters.put(e.getId(), now);
            if (prev == null || GateLogic.onCooldown(e)) continue;
            double d0 = prev.subtract(c).dotProduct(n), d1 = now.subtract(c).dotProduct(n);
            if (d0 == 0 || Math.signum(d0) == Math.signum(d1) && d1 != 0) continue;
            double t = d0 / (d0 - d1);
            Vec3d hit = prev.add(now.subtract(prev).multiply(t));
            Vec3d inPlane = hit.subtract(c);
            inPlane = inPlane.subtract(n.multiply(inPlane.dotProduct(n)));
            if (inPlane.length() > r) continue;
            boolean fromFront = d0 > 0;
            lastCenters.remove(e.getId());
            if (getKind() == GATE) GateLogic.transferToWaypoint(e, this);
            else GateLogic.transfer(e, this, partner, fromFront);
        }
        // 멀어진 엔티티 기록 정리
        Iterator<Integer> it = lastCenters.keySet().iterator();
        while (it.hasNext()) if (!seen.contains(it.next())) it.remove();
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (!getWorld().isClient) GateLogic.untrack(this);
    }

    public void forget(Entity e) {
        lastCenters.remove(e.getId());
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
