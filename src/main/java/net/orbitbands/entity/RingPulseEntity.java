package net.orbitbands.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.world.World;
import net.orbitbands.registry.ModEntities;

/**
 * 눈에 보이기만 하는 고리 파동 (판정 없음).
 *  - STEP      : 공중 발판. 발밑에 수평 고리가 생겼다가 퍼지며 사라짐
 *  - SHOCKWAVE : 일제 사격 충격파. 시선 방향으로 커지는 거대한 고리
 *  - SWITCH    : 형태/색 전환. 몸 둘레로 퍼지는 고리
 *  - DEFLECT   : 방어로 튕겨낸 자리의 작은 고리
 *  - SLAM      : 뇌격 강하 착지. 땅을 따라 퍼지는 번개 고리 + 사방으로 갈라지는 번개 줄기
 *  - PUNCH     : 고리 주먹. 주먹 앞으로 고리 세 겹이 겹쳐 터져 나감
 * 방향은 yaw/pitch (고리의 축 방향).
 */
public class RingPulseEntity extends Entity {
    public static final byte STEP = 0, SHOCKWAVE = 1, SWITCH = 2, DEFLECT = 3, SLAM = 4, PUNCH = 5;

    private static final TrackedData<Byte> KIND = DataTracker.registerData(RingPulseEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Byte> TINT = DataTracker.registerData(RingPulseEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Float> AXIS_YAW = DataTracker.registerData(RingPulseEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> AXIS_PITCH = DataTracker.registerData(RingPulseEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Float> MAX_RADIUS = DataTracker.registerData(RingPulseEntity.class, TrackedDataHandlerRegistry.FLOAT);

    public RingPulseEntity(EntityType<? extends RingPulseEntity> type, World world) {
        super(type, world);
        this.noClip = true;
    }

    public static RingPulseEntity create(World world, double x, double y, double z, byte kind, int tint,
                                         float axisYaw, float axisPitch, float maxRadius) {
        RingPulseEntity e = new RingPulseEntity(ModEntities.PULSE, world);
        e.setPosition(x, y, z);
        e.dataTracker.set(KIND, kind);
        e.dataTracker.set(TINT, (byte) tint);
        e.dataTracker.set(AXIS_YAW, axisYaw);
        e.dataTracker.set(AXIS_PITCH, axisPitch);
        e.dataTracker.set(MAX_RADIUS, maxRadius);
        return e;
    }

    @Override
    protected void initDataTracker() {
        this.dataTracker.startTracking(KIND, STEP);
        this.dataTracker.startTracking(TINT, (byte) 0);
        this.dataTracker.startTracking(AXIS_YAW, 0f);
        this.dataTracker.startTracking(AXIS_PITCH, -90f);
        this.dataTracker.startTracking(MAX_RADIUS, 1f);
    }

    public byte getKind() { return dataTracker.get(KIND); }
    public int getTint() { return dataTracker.get(TINT); }
    public float getAxisYaw() { return dataTracker.get(AXIS_YAW); }
    public float getAxisPitch() { return dataTracker.get(AXIS_PITCH); }
    public float getMaxRadius() { return dataTracker.get(MAX_RADIUS); }

    public int lifetime() {
        return switch (getKind()) {
            case SHOCKWAVE -> 14;
            case SWITCH -> 12;
            case DEFLECT -> 8;
            case SLAM -> 18;
            case PUNCH -> 9;
            default -> 12;
        };
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient && age > lifetime()) discard();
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
