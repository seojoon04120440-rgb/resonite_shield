package net.grapple.entity;

import net.grapple.GrappleConfig;
import net.grapple.logic.GrappleAim;
import net.grapple.logic.GrappleLogic;
import net.grapple.registry.GrappleEntities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Vector3f;

import java.util.UUID;

/**
 * 나노 섬유 줄 하나. 위치는 앵커(또는 묶인 대상)에 둔다 (추적 범위·렌더 컬링 기준).
 * 줄은 LINE_SPEED 로 날아가 (DIST / LINE_SPEED 틱) 그 뒤로 "걸림" 상태가 된다. 서버·클라이언트가 같은 age 로 같은 판단을 한다.
 * 스윙 물리는 줄 주인의 클라이언트가 직접 계산한다 (플레이어 이동은 클라이언트가 정하므로 그래야 끊김이 없다).
 * 서버는 앵커가 진짜 블록인지, 주인이 아직 커프를 들고 있는지, 거리 등을 감시하고 결박·전투를 처리한다.
 */
public class GrappleLineEntity extends Entity {
    public static final int KIND_SWING = 0, KIND_SLING = 1, KIND_ZIP = 2, KIND_BIND = 3, KIND_YANK = 4, KIND_MISS = 5;
    public static final int ARM_RIGHT = 0, ARM_LEFT = 1, ARM_BOTH = 2;
    public static final int RETRACT_TICKS = 4;

    private static final TrackedData<Integer> OWNER = DataTracker.registerData(GrappleLineEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Byte> KIND = DataTracker.registerData(GrappleLineEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Byte> ARM = DataTracker.registerData(GrappleLineEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Byte> SIDE = DataTracker.registerData(GrappleLineEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final TrackedData<Vector3f> ANCHOR = DataTracker.registerData(GrappleLineEntity.class, TrackedDataHandlerRegistry.VECTOR3F);
    private static final TrackedData<Integer> TARGET = DataTracker.registerData(GrappleLineEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> DIST = DataTracker.registerData(GrappleLineEntity.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<Integer> RETRACT = DataTracker.registerData(GrappleLineEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> COLOR = DataTracker.registerData(GrappleLineEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private UUID ownerUuid;
    private BlockPos anchorBlock;
    private boolean attachedFired;
    private int life = 200;

    public GrappleLineEntity(EntityType<? extends GrappleLineEntity> type, World world) {
        super(type, world);
        noClip = true;
    }

    public static GrappleLineEntity create(ServerPlayerEntity owner, int kind, int arm, Vec3d anchor, Direction side,
                                           BlockPos block, LivingEntity target, float[] rgb) {
        GrappleLineEntity e = new GrappleLineEntity(GrappleEntities.LINE, owner.getWorld());
        e.ownerUuid = owner.getUuid();
        e.anchorBlock = block;
        e.dataTracker.set(OWNER, owner.getId());
        e.dataTracker.set(KIND, (byte) kind);
        e.dataTracker.set(ARM, (byte) arm);
        e.dataTracker.set(SIDE, (byte) (side == null ? Direction.UP.getId() : side.getId()));
        e.dataTracker.set(ANCHOR, new Vector3f((float) anchor.x, (float) anchor.y, (float) anchor.z));
        e.dataTracker.set(TARGET, target == null ? -1 : target.getId());
        Vec3d from = GrappleAim.wrist(owner, arm == ARM_LEFT ? 1 : 0, anchor);
        e.dataTracker.set(DIST, (float) Math.max(0.5, from.distanceTo(anchor)));
        e.dataTracker.set(COLOR, ((int) (rgb[0] * 255) << 16) | ((int) (rgb[1] * 255) << 8) | (int) (rgb[2] * 255));
        e.refreshPositionAndAngles(anchor.x, anchor.y, anchor.z, 0, 0);
        if (kind == KIND_MISS) e.life = 12;
        if (kind == KIND_YANK) e.life = 12;
        return e;
    }

    @Override
    protected void initDataTracker() {
        dataTracker.startTracking(OWNER, -1);
        dataTracker.startTracking(KIND, (byte) 0);
        dataTracker.startTracking(ARM, (byte) 0);
        dataTracker.startTracking(SIDE, (byte) 1);
        dataTracker.startTracking(ANCHOR, new Vector3f());
        dataTracker.startTracking(TARGET, -1);
        dataTracker.startTracking(DIST, 1f);
        dataTracker.startTracking(RETRACT, -1);
        dataTracker.startTracking(COLOR, 0xEDF2FA);
    }

    public int getOwnerId() { return dataTracker.get(OWNER); }
    public int getKind() { return dataTracker.get(KIND); }
    public int getArm() { return dataTracker.get(ARM); }
    public Direction getSide() { return Direction.byId(dataTracker.get(SIDE)); }
    public Vec3d getAnchor() { Vector3f v = dataTracker.get(ANCHOR); return new Vec3d(v.x, v.y, v.z); }
    public int getTargetId() { return dataTracker.get(TARGET); }
    public float getDist() { return dataTracker.get(DIST); }
    public int getRetractStart() { return dataTracker.get(RETRACT); }
    public boolean isRetracting() { return getRetractStart() >= 0; }
    public UUID getOwnerUuid() { return ownerUuid; }
    public float[] getColor() {
        int c = dataTracker.get(COLOR);
        return new float[]{((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f};
    }

    public int flyTicks() {
        return Math.max(1, MathHelper.ceil(getDist() / GrappleConfig.LINE_SPEED));
    }

    /** 줄이 날아가는 정도 0~1 */
    public float flyProgress(float td) {
        return MathHelper.clamp((age + td) / flyTicks(), 0f, 1f);
    }

    public boolean isAttached() {
        int k = getKind();
        return !isRetracting() && age >= flyTicks() && k != KIND_MISS;
    }

    /** 몸을 끄는 줄 (스윙·슬링샷·지퍼) */
    public boolean isMobility() {
        int k = getKind();
        return k == KIND_SWING || k == KIND_SLING || k == KIND_ZIP;
    }

    /** 걸린 앵커를 놓고 손목으로 되감는다 (4틱 연출 후 사라짐) */
    public void retract() {
        if (!isRetracting()) dataTracker.set(RETRACT, age);
    }

    @Override
    public void tick() {
        super.tick();
        World w = getWorld();
        if (w.isClient) return;
        Entity ownerE = w.getEntityById(getOwnerId());
        if (!(ownerE instanceof ServerPlayerEntity owner) || !owner.isAlive() || owner.isSpectator() || !owner.getUuid().equals(ownerUuid)) {
            discard();
            return;
        }
        if (isRetracting()) {
            if (age - getRetractStart() >= RETRACT_TICKS) discard();
            return;
        }
        if (age > life && !isMobility()) {
            discard();
            return;
        }
        int kind = getKind();
        if (kind == KIND_BIND || kind == KIND_YANK) {
            Entity t = w.getEntityById(getTargetId());
            if (!(t instanceof LivingEntity le) || !le.isAlive()) {
                discard();
                return;
            }
            setPosition(le.getX(), le.getBodyY(0.5), le.getZ());
            dataTracker.set(ANCHOR, new Vector3f((float) getX(), (float) getY(), (float) getZ()));
            if (!attachedFired && age >= flyTicks()) {
                attachedFired = true;
                if (kind == KIND_BIND) {
                    GrappleLogic.applyBind(owner, le, this);
                } else {
                    GrappleLogic.applyYank(owner, le);
                }
            }
            if (kind == KIND_BIND && attachedFired && !GrappleLogic.isBoundBy(le, owner)) retract();
            return;
        }
        if (kind == KIND_MISS) return;
        // 몸을 끄는 줄
        if (!attachedFired && age >= flyTicks()) {
            attachedFired = true;
            GrappleLogic.onLineAttached(owner, this);
        }
        boolean holding = net.grapple.item.GrappleCuffsItem.isCuffs(owner.getMainHandStack())
                || net.grapple.item.GrappleCuffsItem.isCuffs(owner.getOffHandStack());
        double far = net.grapple.api.GrappleModules.stats(owner).range + 12;
        if (!holding || owner.squaredDistanceTo(getAnchor()) > far * far || owner.hasVehicle()
                || (anchorBlock != null && !GrappleAim.solid(w, anchorBlock))
                || (kind == KIND_ZIP && age > flyTicks() + GrappleConfig.ZIP_MAX_TICKS + 10)) {
            GrappleLogic.release(owner, this, false);
        }
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 128 * 128;
    }

    @Override
    public boolean isAttackable() {
        return false;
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
