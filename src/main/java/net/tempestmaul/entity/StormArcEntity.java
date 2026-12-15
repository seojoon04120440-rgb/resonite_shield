package net.tempestmaul.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.tempestmaul.registry.MaulEntities;
import org.joml.Vector3f;

import java.util.function.Consumer;

/**
 * 눈에만 보이는 번개 (판정은 서버 Lightning 이 따로 한다).
 *  - BOLT : 하늘에서 이 자리로 내리꽂는 벼락. 땅에 섬광 고리, 하늘이 번쩍인다
 *  - ARC  : 이 자리에서 END 까지 이어지는 연쇄 번개 아크
 * 2틱마다 모양을 새로 그려 지직거린다 (렌더러가 age 로 seed 를 바꿈).
 */
public class StormArcEntity extends Entity {
    public static final byte BOLT = 0, ARC = 1;

    private static final TrackedData<Byte> KIND = DataTracker.registerData(StormArcEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Vector3f> END = DataTracker.registerData(StormArcEntity.class, TrackedDataHandlerRegistry.VECTOR3F);
    private static final TrackedData<Float> SCALE = DataTracker.registerData(StormArcEntity.class, TrackedDataHandlerRegistry.FLOAT);

    /** 클라이언트가 채움: 처음 보일 때 하늘 번쩍임·화면 흔들림. */
    public static Consumer<StormArcEntity> CLIENT_FIRST_TICK = e -> { };

    public StormArcEntity(EntityType<? extends StormArcEntity> type, World world) {
        super(type, world);
        this.noClip = true;
    }

    public static StormArcEntity bolt(World world, Vec3d ground, float scale) {
        StormArcEntity e = new StormArcEntity(MaulEntities.ARC, world);
        e.setPosition(ground.x, ground.y, ground.z);
        e.dataTracker.set(KIND, BOLT);
        e.dataTracker.set(SCALE, scale);
        e.dataTracker.set(END, new Vector3f((float) ground.x, (float) ground.y, (float) ground.z));
        return e;
    }

    public static StormArcEntity arc(World world, Vec3d from, Vec3d to, float scale) {
        StormArcEntity e = new StormArcEntity(MaulEntities.ARC, world);
        e.setPosition(from.x, from.y, from.z);
        e.dataTracker.set(KIND, ARC);
        e.dataTracker.set(SCALE, scale);
        e.dataTracker.set(END, new Vector3f((float) to.x, (float) to.y, (float) to.z));
        return e;
    }

    @Override
    protected void initDataTracker() {
        this.dataTracker.startTracking(KIND, BOLT);
        this.dataTracker.startTracking(END, new Vector3f());
        this.dataTracker.startTracking(SCALE, 1f);
    }

    public byte getKind() { return dataTracker.get(KIND); }
    public float getScale() { return dataTracker.get(SCALE); }

    public Vec3d getEnd() {
        Vector3f v = dataTracker.get(END);
        return new Vec3d(v.x, v.y, v.z);
    }

    public int lifetime() {
        return getKind() == BOLT ? 12 : 8;
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            if (age == 1) CLIENT_FIRST_TICK.accept(this);
        } else if (age > lifetime()) {
            discard();
        }
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 160 * 160;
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
