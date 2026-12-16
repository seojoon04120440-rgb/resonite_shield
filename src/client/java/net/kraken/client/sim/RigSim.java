package net.kraken.client.sim;

import net.kraken.KrakenConfig;
import net.kraken.client.KrakenController;
import net.kraken.item.KrakenRigItem;
import net.kraken.network.KrakenNet;
import net.kraken.registry.KrakenSounds;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/**
 * 한 플레이어의 촉수 4개 물리 시뮬레이션 (클라이언트, 20틱).
 *
 * 역할: 위 두 개(0,1)는 "팔" — 쥐기·찌르기·던지기·대기 자세. 아래 두 개(2,3)는 "다리" — 떠서 걷기에서 땅을 짚는다.
 * 벽 타기에서만 네 개 모두 벽에 박는다. 그냥 걸을 때는 아무것도 땅에 박지 않는다 (몸 옆에서 같이 흔들리며 따라옴).
 *
 * 길이: 촉수마다 길이가 목표까지의 거리에 맞춰 늘고 줄어든다 (최소 1.4 ~ 최대 5/6.5블록).
 * 마디 26개가 그 길이를 나눠 가지므로 늘어나도 마디 간격이 고르게 유지되고, 절대 최대 길이를 넘지 않는다
 * (마지막에 뿌리부터 마디 간격을 강제로 맞추는 단계가 있어 늘어진 고무줄처럼 15~20블록 끌려가는 일이 없다).
 * 짚은 자리가 닿을 수 있는 거리를 넘어가면 즉시 떼고 새 자리로 옮긴다.
 *
 * 강성: 관절 하나당 최대 약 35도, 감쇠를 높여 흐물거리지 않고 묵직하게 휜다.
 */
public final class RigSim {
    public static final int T = 4, N = KrakenConfig.NODES;
    public static final int NONE = 0, STRIKE = 1, GRAB = 2, THROW = 3;

    public final int ownerId;
    public final Vec3d[][] p = new Vec3d[T][N], old = new Vec3d[T][N], last = new Vec3d[T][N];
    public final float[] claw = new float[T], clawPrev = new float[T];
    public final float[] spin = new float[T];
    /** 촉수별 현재 길이 (블록) */
    public final double[] len = new double[T];
    public float ext = 0f, extPrev = 0f;
    public boolean deployed, reinforced, initialized;
    public boolean climbing, hovering;

    private final Vec3d[] plant = new Vec3d[T];
    private final Vec3d[] stepFrom = new Vec3d[T], stepTo = new Vec3d[T];
    private final long[] stepStart = new long[T];
    private final boolean[] stepping = new boolean[T];

    private final int[] action = new int[T];
    private final long[] actionStart = new long[T];
    private final Vec3d[] actionPoint = new Vec3d[T];
    private final int[] actionEntity = new int[T];
    private long sweepStart = -1000, leapStart = -1000;
    public final Vec3d[][] trail = new Vec3d[T][6];
    public final boolean[] trailOn = new boolean[T];
    private long lastServo;

    /** 마디 가중치 (뿌리 쪽이 길고 끝으로 갈수록 짧음), 합 = 1 */
    private static final double[] W = new double[N - 1];

    static {
        double sum = 0;
        for (int j = 0; j < N - 1; j++) {
            W[j] = 1.0 - 0.3 * j / (N - 2.0);
            sum += W[j];
        }
        for (int j = 0; j < N - 1; j++) W[j] /= sum;
    }

    public static final double MIN_LEN = 1.4, RETRACTED_LEN = 0.75;

    public RigSim(int ownerId) {
        this.ownerId = ownerId;
        for (int i = 0; i < T; i++) {
            action[i] = NONE;
            actionEntity[i] = -1;
            len[i] = RETRACTED_LEN;
        }
    }

    private static boolean upper(int i) {
        return i < 2;
    }

    private static int side(int i) {
        return (i % 2 == 0) ? 1 : -1;
    }

    public static Vec3d[] frame(AbstractClientPlayerEntity pl, float td) {
        float by = MathHelper.lerpAngleDegrees(td, pl.prevBodyYaw, pl.bodyYaw) * MathHelper.RADIANS_PER_DEGREE;
        return new Vec3d[]{new Vec3d(-MathHelper.cos(by), 0, -MathHelper.sin(by)), new Vec3d(-MathHelper.sin(by), 0, MathHelper.cos(by))};
    }

    public static Vec3d socket(AbstractClientPlayerEntity pl, int i, Vec3d pos, Vec3d right, Vec3d fwd) {
        double h = (upper(i) ? 1.3 : 0.92) * (pl.isInSneakingPose() ? 0.85 : 1.0);
        return pos.add(0, h, 0).add(right.multiply(0.17 * side(i))).subtract(fwd.multiply(pl.isInSneakingPose() ? 0.32 : 0.2));
    }

    private static Vec3d socketDir(int i, Vec3d right, Vec3d fwd) {
        return fwd.multiply(-1).add(right.multiply(0.65 * side(i))).add(0, upper(i) ? 0.55 : -0.15, 0).normalize();
    }

    private double maxLen() {
        return KrakenConfig.MAX_LEN[KrakenConfig.tier(reinforced)];
    }

    private double seg(int i, int j) {
        return len[i] * W[j];
    }

    // ── 서버 동작 알림 ──

    public void onAction(int a, int tentacle, int entityId, Vec3d point, long now) {
        int t = MathHelper.clamp(tentacle, 0, T - 1);
        switch (a) {
            case KrakenNet.A_STRIKE -> setAction(t, STRIKE, now, point, -1);
            case KrakenNet.A_GRAB -> setAction(t, GRAB, now, point, entityId);
            case KrakenNet.A_RELEASE -> { if (action[t] == GRAB) action[t] = NONE; }
            case KrakenNet.A_THROW -> setAction(t, THROW, now, point, entityId);
            case KrakenNet.A_SWEEP -> {
                sweepStart = now;
                for (int i = 0; i < T; i++) if (action[i] != GRAB) action[i] = NONE;
                clearPlants();
            }
            case KrakenNet.A_LEAP -> leapStart = now;
            case KrakenNet.A_RETRACT -> {
                for (int i = 0; i < T; i++) action[i] = NONE;
                clearPlants();
            }
            default -> { }
        }
    }

    private void setAction(int t, int type, long now, Vec3d point, int entity) {
        action[t] = type;
        actionStart[t] = now;
        actionPoint[t] = point;
        actionEntity[t] = entity;
        plant[t] = null;
        stepping[t] = false;
    }

    private void clearPlants() {
        for (int i = 0; i < T; i++) {
            plant[i] = null;
            stepping[i] = false;
        }
    }

    // ── 매 틱 ──

    public void tick(AbstractClientPlayerEntity pl, ClientWorld w, long now) {
        ItemStack rig = KrakenRigItem.held(pl);
        boolean wasDeployed = deployed;
        deployed = KrakenRigItem.isDeployed(rig);
        reinforced = KrakenRigItem.isReinforced(rig);
        if (wasDeployed && !deployed) clearPlants();
        extPrev = ext;
        ext += ((deployed ? 1f : 0f) - ext) * 0.25f;
        for (int i = 0; i < T; i++) clawPrev[i] = claw[i];

        Vec3d pos = pl.getPos();
        Vec3d[] fr = frame(pl, 1f);
        Vec3d right = fr[0], fwd = fr[1];

        if (!initialized) {
            for (int i = 0; i < T; i++) {
                Vec3d s = socket(pl, i, pos, right, fwd), d = socketDir(i, right, fwd);
                Vec3d at = s;
                for (int j = 0; j < N; j++) {
                    if (j > 0) at = at.add(d.multiply(seg(i, j - 1)));
                    p[i][j] = at;
                    old[i][j] = at;
                    last[i][j] = at;
                }
            }
            initialized = true;
        }

        if (pl == MinecraftClient.getInstance().player) {
            climbing = KrakenController.climbing;
            hovering = KrakenController.hovering;
        } else {
            boolean wall = !pl.isOnGround() && wallAhead(w, pl, fwd) != null;
            climbing = deployed && wall && Math.abs(pl.getVelocity().y) < 0.6;
            hovering = deployed && !pl.isOnGround() && !climbing && groundBelow(w, pl, pos, KrakenConfig.HOVER_PROBE) != null;
        }

        int tier = KrakenConfig.tier(reinforced);
        double sweepAge = now - sweepStart;
        boolean sweeping = deployed && sweepAge >= 0 && sweepAge < 14;
        boolean leaping = now - leapStart < 5;
        BlockHitResult wallHit = climbing ? wallAhead(w, pl, fwd) : null;
        double maxLen = maxLen();
        Vec3d vel = pl.getVelocity();
        double speed = Math.hypot(vel.x, vel.z);

        for (int i = 0; i < T; i++) {
            Vec3d base = socket(pl, i, pos, right, fwd);
            Vec3d bdir = socketDir(i, right, fwd);
            Vec3d target;
            double k;
            boolean pin = false;
            float clawT;
            double arch = 0.2;
            double tAge = now - actionStart[i];
            boolean fastReach = false;

            if (!deployed) {
                target = base.add(bdir.multiply(RETRACTED_LEN));
                k = 0.3;
                clawT = 0f;
            } else if (action[i] == GRAB) {
                Entity e = w.getEntityById(actionEntity[i]);
                if (e == null || !e.isAlive()) {
                    action[i] = NONE;
                    target = idleArm(pl, i, right, fwd, now);
                    k = 0.2;
                    clawT = 0.6f;
                } else {
                    target = e.getPos().add(0, e.getHeight() * 0.5, 0);
                    k = 0.7;
                    pin = true;
                    clawT = 0.12f;
                    arch = 0.3;
                    fastReach = true;
                }
            } else if (action[i] == STRIKE && tAge < 10) {
                Vec3d pt = actionPoint[i];
                if (tAge < 2) {
                    target = base.add(fwd.multiply(-0.5)).add(0, 1.3, 0).add(right.multiply(0.5 * side(i)));
                    k = 0.35;
                    clawT = 0.9f;
                } else if (tAge < 6) {
                    target = pt;
                    k = 0.65;
                    clawT = 0f;
                    arch = 0.3;
                    fastReach = true;
                } else {
                    target = pt.lerp(idleArm(pl, i, right, fwd, now), (tAge - 6) / 4.0);
                    k = 0.3;
                    clawT = 0.3f;
                }
            } else if (action[i] == THROW && tAge < 8) {
                target = tAge < 2 ? base.add(0, 1.5, 0).add(fwd.multiply(-0.3)) : actionPoint[i];
                k = tAge < 2 ? 0.4 : 0.55;
                clawT = tAge < 3 ? 0.1f : 1f;
                arch = 0.3;
                fastReach = tAge >= 2;
            } else if (sweeping) {
                double ph = sweepAge / 14.0;
                double ang = Math.atan2(right.z, right.x) + i * Math.PI / 2 + ph * Math.PI * 2.2;
                double R = Math.min(KrakenConfig.SWEEP_RADIUS[tier] * 0.8, maxLen * 0.85);
                target = pos.add(Math.cos(ang) * R, 1.0 + 0.3 * Math.sin(ph * Math.PI + i), Math.sin(ang) * R);
                k = 0.55;
                clawT = 0f;
                arch = 0.1;
                fastReach = true;
            } else {
                if (action[i] != NONE && action[i] != GRAB) action[i] = NONE;
                Vec3d foot = null;
                if (climbing && wallHit != null) {
                    foot = legOnWall(w, pl, i, wallHit, base, now);
                } else if (leaping && plant[i] != null && !upper(i)) {
                    foot = plant[i];
                } else if (hovering && !upper(i)) {
                    foot = legOnGround(w, pl, i, right, fwd, base, now);
                } else {
                    plant[i] = null;
                    stepping[i] = false;
                }
                if (foot != null) {
                    target = foot;
                    pin = !stepping[i];
                    k = stepping[i] ? 0.5 : 0.75;
                    clawT = stepping[i] ? 0.7f : 0.05f;
                    arch = 0.4;
                } else if (upper(i)) {
                    target = idleArm(pl, i, right, fwd, now);
                    k = 0.15;
                    clawT = 0.45f + 0.3f * MathHelper.sin((now + i * 13) * 0.06f);
                    arch = 0.25;
                } else {
                    // 그냥 걸을 때 / 공중: 땅에 박지 않고 몸 옆·뒤에서 걸음에 맞춰 흔들리며 따라온다
                    float sway = MathHelper.sin((now + i * 10) * 0.35f) * (float) Math.min(1, speed * 6);
                    double groundY = pl.isOnGround() ? pos.y + 0.35 : pos.y - 0.3 - Math.min(1.2, Math.max(0, -vel.y));
                    target = new Vec3d(pos.x, groundY, pos.z).add(right.multiply(1.0 * side(i))).add(fwd.multiply(-0.55 + 0.45 * sway * side(i)));
                    k = 0.12;
                    clawT = 0.6f;
                    arch = 0.35;
                }
            }

            // 길이: 목표까지 거리에 맞춰 늘고 줄어든다
            double want = deployed ? MathHelper.clamp(base.distanceTo(target) * 1.12 + 0.35, MIN_LEN, maxLen) : RETRACTED_LEN;
            double rate = fastReach ? 0.55 : 0.2;
            len[i] += (want - len[i]) * rate;

            claw[i] += (clawT - claw[i]) * 0.35f;
            if (!deployed && len[i] < RETRACTED_LEN + 0.25) {
                rigid(i, base, bdir);
                trailOn[i] = false;
                continue;
            }
            simulate(w, i, base, bdir, target, k, pin, arch);

            Vec3d tip = p[i][N - 1];
            boolean fast = tip.distanceTo(old[i][N - 1]) > 0.5;
            trailOn[i] = reinforced && fast;
            System.arraycopy(trail[i], 0, trail[i], 1, trail[i].length - 1);
            trail[i][0] = tip;
            if (reinforced && fast && w.random.nextFloat() < 0.5f) w.addParticle(ParticleTypes.ELECTRIC_SPARK, tip.x, tip.y, tip.z, 0, 0, 0);
            spin[i] += (float) (tip.distanceTo(old[i][N - 1]) * 0.4);
        }

        if (deployed && now - lastServo > 18) {
            double move = 0;
            for (int i = 0; i < T; i++) move += p[i][N - 1].distanceTo(old[i][N - 1]);
            if (move > 1.2) {
                lastServo = now;
                w.playSound(pos.x, pos.y + 1, pos.z, KrakenSounds.SERVO, SoundCategory.PLAYERS, 0.25f, 0.85f + w.random.nextFloat() * 0.3f, false);
            }
        }
    }

    /** 위 팔 대기 자세: 어깨 위 양옆에서 집게를 시선 쪽으로 겨누고 천천히 숨 쉬듯 */
    private Vec3d idleArm(AbstractClientPlayerEntity pl, int i, Vec3d right, Vec3d fwd, long now) {
        float t = (now + i * 37) * 0.035f;
        Vec3d look = pl.getRotationVec(1f);
        Vec3d flat = new Vec3d(look.x, 0, look.z);
        flat = flat.lengthSquared() < 1.0E-4 ? fwd : flat.normalize();
        return pl.getPos().add(0, 2.3 + 0.18 * MathHelper.sin(t), 0)
                .add(right.multiply(side(i) * (1.25 + 0.12 * MathHelper.cos(t * 1.3f))))
                .add(flat.multiply(0.7 + 0.15 * MathHelper.sin(t * 0.7f)));
    }

    // ── 짚기 ──

    private static Vec3d groundBelow(ClientWorld w, AbstractClientPlayerEntity pl, Vec3d at, double depth) {
        BlockHitResult h = w.raycast(new RaycastContext(at.add(0, 0.5, 0), at.add(0, -depth, 0), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, pl));
        return h.getType() == HitResult.Type.BLOCK ? h.getPos() : null;
    }

    private static BlockHitResult wallAhead(ClientWorld w, AbstractClientPlayerEntity pl, Vec3d fwd) {
        Vec3d look = pl.getRotationVec(1f);
        Vec3d flat = new Vec3d(look.x, 0, look.z);
        flat = flat.lengthSquared() < 1.0E-4 ? fwd : flat.normalize();
        Vec3d from = pl.getPos().add(0, 1.0, 0);
        BlockHitResult h = w.raycast(new RaycastContext(from, from.add(flat.multiply(1.6)), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, pl));
        if (h.getType() != HitResult.Type.BLOCK || h.getSide().getAxis().isVertical()) return null;
        return h;
    }

    private Vec3d legOnGround(ClientWorld w, AbstractClientPlayerEntity pl, int i, Vec3d right, Vec3d fwd, Vec3d base, long now) {
        Vec3d vel = pl.getVelocity();
        Vec3d lead = new Vec3d(vel.x, 0, vel.z).multiply(5);
        Vec3d desired = pl.getPos().add(right.multiply(1.5 * side(i))).add(fwd.multiply(0.4 * side(i))).add(lead);
        BlockHitResult h = w.raycast(new RaycastContext(desired.add(0, 2.0, 0), desired.add(0, -KrakenConfig.HOVER_PROBE - 0.5, 0),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, pl));
        if (h.getType() != HitResult.Type.BLOCK) {
            plant[i] = null;
            stepping[i] = false;
            return null;
        }
        return step(w, i, h.getPos(), h.getSide(), base, now, 1.2);
    }

    private Vec3d legOnWall(ClientWorld w, AbstractClientPlayerEntity pl, int i, BlockHitResult wall, Vec3d base, long now) {
        Vec3d n = Vec3d.of(wall.getSide().getVector());
        Vec3d wr = new Vec3d(-n.z, 0, n.x);
        double lat = (upper(i) ? 0.9 : 1.1) * side(i);
        double h = upper(i) ? 1.9 : 0.3;
        Vec3d desired = new Vec3d(pl.getX(), pl.getY() + h, pl.getZ()).add(wr.multiply(lat)).add(0, pl.getVelocity().y * 4, 0);
        BlockHitResult hit = w.raycast(new RaycastContext(desired.add(n.multiply(1.2)), desired.subtract(n.multiply(2.5)),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, pl));
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        return step(w, i, hit.getPos(), hit.getSide(), base, now, 1.0);
    }

    /**
     * 짚은 자리가 너무 멀어지면 들어 올려 옮긴다 (4틱). 같은 쪽 짝이 옮기는 중이면 기다린다.
     * 닿을 수 있는 거리(최대 길이의 90%)를 넘어가면 기다리지 않고 바로 뗀다.
     */
    private Vec3d step(ClientWorld w, int i, Vec3d to, Direction side, Vec3d base, long now, double threshold) {
        Vec3d sink = to.subtract(Vec3d.of(side.getVector()).multiply(0.1));
        double reach = maxLen() * 0.9;
        if (base.distanceTo(sink) > reach) {
            plant[i] = null;
            stepping[i] = false;
            return null;
        }
        if (stepping[i]) {
            double s = (now - stepStart[i]) / 4.0;
            if (s >= 1) {
                stepping[i] = false;
                plant[i] = stepTo[i];
                onPlant(w, plant[i], side);
                return plant[i];
            }
            Vec3d lift = Vec3d.of(side.getVector()).multiply(Math.sin(Math.PI * s) * 0.8);
            return stepFrom[i].lerp(stepTo[i], s).add(lift);
        }
        boolean tooFar = plant[i] != null && base.distanceTo(plant[i]) > reach;
        if (plant[i] == null || tooFar) {
            stepFrom[i] = p[i][N - 1];
            stepTo[i] = sink;
            stepStart[i] = now;
            stepping[i] = true;
            plant[i] = null;
            return stepFrom[i];
        }
        int partner = upper(i) ? (i ^ 1) : (i ^ 1);
        if (plant[i].distanceTo(sink) > threshold && !stepping[partner]) {
            stepFrom[i] = plant[i];
            stepTo[i] = sink;
            stepStart[i] = now;
            stepping[i] = true;
        }
        return plant[i];
    }

    private void onPlant(ClientWorld w, Vec3d at, Direction side) {
        BlockPos bp = BlockPos.ofFloored(at.subtract(Vec3d.of(side.getVector()).multiply(0.2)));
        BlockState s = w.getBlockState(bp);
        if (!s.isAir()) {
            for (int k = 0; k < 5; k++) {
                w.addParticle(new BlockStateParticleEffect(ParticleTypes.BLOCK, s), at.x, at.y, at.z,
                        (w.random.nextDouble() - 0.5) * 0.3, 0.15, (w.random.nextDouble() - 0.5) * 0.3);
            }
        }
        boolean wall = side.getAxis().isHorizontal();
        w.playSound(at.x, at.y, at.z, wall ? KrakenSounds.STAB : KrakenSounds.STEP, SoundCategory.PLAYERS,
                wall ? 0.55f : 0.4f, 0.85f + w.random.nextFloat() * 0.3f, false);
    }

    // ── 물리 ──

    private void rigid(int i, Vec3d base, Vec3d bdir) {
        Vec3d[] q = p[i], o = old[i], l = last[i];
        Vec3d down = new Vec3d(0, -1, 0);
        Vec3d d = bdir, at = base;
        for (int j = 0; j < N; j++) {
            l[j] = q[j];
            if (j > 0) {
                d = d.add(down.multiply(0.05)).normalize();
                at = at.add(d.multiply(seg(i, j - 1)));
            }
            q[j] = at;
            o[j] = at;
        }
    }

    private void simulate(ClientWorld w, int i, Vec3d base, Vec3d bdir, Vec3d target, double k, boolean pin, double arch) {
        Vec3d[] q = p[i], o = old[i], l = last[i];
        for (int j = 0; j < N; j++) l[j] = q[j];
        // 적분 (감쇠 높게 → 묵직하게)
        for (int j = 3; j < N; j++) {
            Vec3d v = q[j].subtract(o[j]).multiply(0.8);
            o[j] = q[j];
            q[j] = q[j].add(v).add(0, -0.008, 0);
        }
        // 뿌리 3마디 고정
        Vec3d at = base;
        for (int j = 0; j < 3; j++) {
            if (j > 0) at = at.add(bdir.multiply(seg(i, j - 1)));
            q[j] = at;
            o[j] = at;
        }
        double total = len[i];
        boolean hardPin = pin && base.distanceTo(target) < total * 0.95;
        if (hardPin) q[N - 1] = target;
        else q[N - 1] = q[N - 1].add(target.subtract(q[N - 1]).multiply(k));
        // 아치
        int g = (int) (N * 0.42);
        Vec3d mid = base.lerp(target, 0.42).add(0, arch * base.distanceTo(target) + 0.25, 0);
        q[g] = q[g].add(mid.subtract(q[g]).multiply(0.08));

        for (int it = 0; it < 12; it++) {
            for (int j = 0; j < N - 1; j++) {
                double wa = j < 3 ? 0 : 1, wb = (j + 1 < 3) || (hardPin && j + 1 == N - 1) ? 0 : 1;
                if (wa + wb == 0) continue;
                Vec3d d = q[j + 1].subtract(q[j]);
                double dl = d.length();
                if (dl < 1.0E-6) continue;
                Vec3d corr = d.multiply((dl - seg(i, j)) / dl / (wa + wb));
                if (wa > 0) q[j] = q[j].add(corr.multiply(wa));
                if (wb > 0) q[j + 1] = q[j + 1].subtract(corr.multiply(wb));
            }
            // 굽힘 제한: 관절 하나당 약 35도
            for (int j = 1; j < N - 2; j++) {
                Vec3d d = q[j + 2].subtract(q[j]);
                double dl = d.length();
                double min = (seg(i, j) + seg(i, j + 1)) * 0.953;
                if (dl < min && dl > 1.0E-6) {
                    Vec3d push = d.multiply((min - dl) / dl * 0.5);
                    boolean fa = j < 3, fc = (j + 2 < 3) || (hardPin && j + 2 == N - 1);
                    if (!fa) q[j] = q[j].subtract(push.multiply(fc ? 2 : 1));
                    if (!fc) q[j + 2] = q[j + 2].add(push.multiply(fa ? 2 : 1));
                }
            }
        }
        // 최종: 뿌리부터 마디 간격을 강제로 맞춘다 → 절대 늘어나지 않음
        for (int j = 3; j < N; j++) {
            Vec3d d = q[j].subtract(q[j - 1]);
            double dl = d.length();
            double sl = seg(i, j - 1);
            if (dl > sl * 1.02 && dl > 1.0E-6) q[j] = q[j - 1].add(d.multiply(sl / dl));
        }
        // 블록 속으로 파고들지 않게 (짚은 끝 근처는 예외)
        int lim = hardPin ? N - 3 : N;
        for (int j = 3; j < lim; j += 2) {
            BlockPos bp = BlockPos.ofFloored(q[j]);
            if (w.getBlockState(bp).isSolidBlock(w, bp)) q[j] = o[j];
        }
    }

    public Vec3d node(int i, int j, float td) {
        return last[i][j].lerp(p[i][j], td);
    }

    public float clawOpen(int i, float td) {
        return MathHelper.lerp(td, clawPrev[i], claw[i]);
    }
}
