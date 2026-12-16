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
 * 각 촉수 = 마디 26개의 Verlet 체인:
 *  - 뿌리 3마디는 하네스 소켓에 고정 (등에서 뒤·옆으로 뻗어 나오는 방향)
 *  - 끝(집게)은 상태별 목표점으로 끌리거나(유연하게 따라옴) 짚은 곳에 박힌다(고정)
 *  - 가운데 마디를 위로 당겨 영상처럼 높게 아치를 그리며 넘어오게 한다
 *  - 길이 제약 + 굽힘 제약(관절 하나당 최대 ~50도) + 약한 중력 + 감쇠 → 묵직하게 휘고 처지고 늦게 따라오는 유연성
 *  - 마디가 블록 속으로 들어가지 않게 (짚은 끝은 예외)
 * 다리 역할: 땅·벽의 실제 블록 면을 찾아 짚고, 몸이 움직여 멀어지면 대각선 짝끼리 번갈아 들어 옮겨 짚는다 (발소리·파편).
 */
public final class RigSim {
    public static final int T = 4, N = KrakenConfig.NODES;
    public static final int NONE = 0, STRIKE = 1, GRAB = 2, THROW = 3;

    public final int ownerId;
    public final Vec3d[][] p = new Vec3d[T][N], old = new Vec3d[T][N], last = new Vec3d[T][N];
    public final float[] claw = new float[T], clawPrev = new float[T];
    public final float[] spin = new float[T];
    public float ext = 0.22f, extPrev = 0.22f;
    public boolean deployed, reinforced, initialized;
    public boolean climbing, hovering;

    // 짚기
    private final Vec3d[] plant = new Vec3d[T];
    private final Vec3d[] stepFrom = new Vec3d[T], stepTo = new Vec3d[T];
    private final long[] stepStart = new long[T];
    private final boolean[] stepping = new boolean[T];
    private final Direction[] plantSide = new Direction[T];

    // 동작
    private final int[] action = new int[T];
    private final long[] actionStart = new long[T];
    private final Vec3d[] actionPoint = new Vec3d[T];
    private final int[] actionEntity = new int[T];
    private long sweepStart = -1000, leapStart = -1000;
    private Vec3d sweepCenter = Vec3d.ZERO;
    /** 강화형 잔상용 집게 끝 기록 */
    public final Vec3d[][] trail = new Vec3d[T][6];
    public final boolean[] trailOn = new boolean[T];

    private long lastServo;

    public RigSim(int ownerId) {
        this.ownerId = ownerId;
        for (int i = 0; i < T; i++) {
            action[i] = NONE;
            actionEntity[i] = -1;
        }
    }

    // ── 하네스 소켓 ──

    private static boolean upper(int i) {
        return i < 2;
    }

    private static int side(int i) {
        return (i % 2 == 0) ? 1 : -1;
    }

    public static Vec3d[] frame(AbstractClientPlayerEntity pl, float td) {
        float by = MathHelper.lerpAngleDegrees(td, pl.prevBodyYaw, pl.bodyYaw) * MathHelper.RADIANS_PER_DEGREE;
        Vec3d right = new Vec3d(-MathHelper.cos(by), 0, -MathHelper.sin(by));
        Vec3d fwd = new Vec3d(-MathHelper.sin(by), 0, MathHelper.cos(by));
        return new Vec3d[]{right, fwd};
    }

    public static Vec3d socket(AbstractClientPlayerEntity pl, int i, Vec3d pos, Vec3d right, Vec3d fwd) {
        double h = (upper(i) ? 1.3 : 0.92) * (pl.isInSneakingPose() ? 0.85 : 1.0);
        return pos.add(0, h, 0).add(right.multiply(0.17 * side(i))).subtract(fwd.multiply(pl.isInSneakingPose() ? 0.32 : 0.2));
    }

    private static Vec3d socketDir(int i, Vec3d right, Vec3d fwd) {
        return fwd.multiply(-1).add(right.multiply(0.65 * side(i))).add(0, upper(i) ? 0.55 : -0.15, 0).normalize();
    }

    private double segLen(int j) {
        double taper = 1.0 - 0.25 * j / (N - 1.0);
        return KrakenConfig.SEG_LEN * taper * ext;
    }

    public double totalLen() {
        double s = 0;
        for (int j = 0; j < N - 1; j++) s += segLen(j);
        return s;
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
                sweepCenter = point;
                for (int i = 0; i < T; i++) if (action[i] != GRAB) action[i] = NONE;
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
        ext += ((deployed ? 1f : 0.22f) - ext) * 0.22f;
        for (int i = 0; i < T; i++) clawPrev[i] = claw[i];

        Vec3d pos = pl.getPos();
        Vec3d[] fr = frame(pl, 1f);
        Vec3d right = fr[0], fwd = fr[1];
        Vec3d up = new Vec3d(0, 1, 0);

        if (!initialized) {
            for (int i = 0; i < T; i++) {
                Vec3d s = socket(pl, i, pos, right, fwd), d = socketDir(i, right, fwd);
                for (int j = 0; j < N; j++) {
                    p[i][j] = s.add(d.multiply(segLen(0) * j)).add(0, -0.02 * j, 0);
                    old[i][j] = p[i][j];
                    last[i][j] = p[i][j];
                }
            }
            initialized = true;
        }

        // 원격 플레이어는 상태를 추정, 내 플레이어는 컨트롤러가 안다
        if (pl == MinecraftClient.getInstance().player) {
            climbing = KrakenController.climbing;
            hovering = KrakenController.hovering;
        } else {
            boolean wall = !pl.isOnGround() && wallAhead(w, pl, fwd) != null;
            climbing = deployed && wall && Math.abs(pl.getVelocity().y) < 0.6;
            hovering = deployed && !pl.isOnGround() && !climbing && groundBelow(w, pos, KrakenConfig.HOVER_PROBE) != null;
        }

        int tier = KrakenConfig.tier(reinforced);
        double sweepAge = now - sweepStart;
        boolean sweeping = deployed && sweepAge >= 0 && sweepAge < 14;
        boolean leaping = now - leapStart < 5;
        Vec3d look = pl.getRotationVec(1f);
        BlockHitResult wallHit = climbing ? wallAhead(w, pl, fwd) : null;

        for (int i = 0; i < T; i++) {
            Vec3d base = socket(pl, i, pos, right, fwd);
            Vec3d bdir = socketDir(i, right, fwd);
            Vec3d target;
            double k;
            boolean pin = false;
            float clawT;
            double arch = 0.2;
            double tAge = now - actionStart[i];

            if (!deployed) {
                // 수납: 등 뒤로 감아 붙인다
                target = base.add(socketDir(i, right, fwd).multiply(0.75)).add(0, -0.15, 0);
                k = 0.35;
                clawT = 0f;
                arch = 0.05;
            } else if (action[i] == GRAB) {
                Entity e = w.getEntityById(actionEntity[i]);
                if (e == null || !e.isAlive()) {
                    action[i] = NONE;
                    target = idleUpper(pl, i, base, right, fwd, now);
                    k = 0.2;
                    clawT = 0.6f;
                } else {
                    target = e.getPos().add(0, e.getHeight() * 0.5, 0);
                    k = 0.75;
                    pin = true;
                    clawT = 0.12f;
                    arch = 0.3;
                }
            } else if (action[i] == STRIKE && tAge < 10) {
                Vec3d pt = actionPoint[i];
                if (tAge < 2) {
                    target = base.add(fwd.multiply(-0.6)).add(0, 1.4, 0).add(right.multiply(0.6 * side(i)));
                    k = 0.35;
                    clawT = 0.9f;
                } else if (tAge < 6) {
                    target = pt;
                    k = 0.72;
                    clawT = 0f;
                    arch = 0.35;
                } else {
                    target = pt.lerp(idleUpper(pl, i, base, right, fwd, now), (tAge - 6) / 4.0);
                    k = 0.3;
                    clawT = 0.3f;
                }
            } else if (action[i] == THROW && tAge < 8) {
                target = tAge < 2 ? base.add(0, 1.6, 0).add(fwd.multiply(-0.4)) : actionPoint[i];
                k = tAge < 2 ? 0.4 : 0.6;
                clawT = tAge < 3 ? 0.1f : 1f;
                arch = 0.3;
            } else if (sweeping) {
                double ph = sweepAge / 14.0;
                double ang = Math.atan2(right.z, right.x) + i * Math.PI / 2 + ph * Math.PI * 2.2;
                double R = KrakenConfig.SWEEP_RADIUS[tier] * 0.85;
                target = pos.add(Math.cos(ang) * R, 1.0 + 0.4 * Math.sin(ph * Math.PI + i), Math.sin(ang) * R);
                k = 0.6;
                clawT = 0f;
                arch = 0.1;
            } else {
                if (action[i] != NONE && action[i] != GRAB) action[i] = NONE;
                // 다리로 짚기 / 벽에 박기 / 대기
                Vec3d foot = null;
                if (climbing && wallHit != null) {
                    foot = legOnWall(w, pl, i, wallHit, right, now);
                } else if (leaping && plant[i] != null) {
                    foot = plant[i];
                } else {
                    boolean legMode = hovering || (!upper(i) && pl.isOnGround()) || (!upper(i) && groundBelow(w, pos, 2.5) != null);
                    if (legMode) foot = legOnGround(w, pl, i, right, fwd, now, hovering);
                    else plant[i] = null;
                }
                if (foot != null) {
                    target = foot;
                    pin = !stepping[i];
                    k = stepping[i] ? 0.55 : 0.8;
                    clawT = stepping[i] ? 0.7f : 0.05f;
                    arch = hovering ? 0.45 : 0.35;
                } else if (upper(i)) {
                    target = idleUpper(pl, i, base, right, fwd, now);
                    k = 0.16;
                    clawT = 0.45f + 0.35f * MathHelper.sin((now + i * 13) * 0.07f);
                    arch = 0.25;
                } else {
                    // 공중: 아래로 늘어뜨려 흔들림
                    target = pos.add(right.multiply(1.0 * side(i))).add(fwd.multiply(-0.4)).add(0, -0.4 - Math.min(1.5, Math.max(0, -pl.getVelocity().y)), 0);
                    k = 0.08;
                    clawT = 0.8f;
                    arch = 0.1;
                }
            }

            claw[i] += (clawT - claw[i]) * 0.35f;
            if (!deployed && ext < 0.45f) {
                // 접힌 상태: 물리 없이 소켓에 단단히 고정 (집게가 흔들리지 않게), 끝이 살짝 아래로 말림
                rigid(i, base, bdir);
                trailOn[i] = false;
                continue;
            }
            simulate(w, i, base, bdir, target, k, pin, arch, up);

            // 잔상 (강화형, 빠른 동작 중)
            Vec3d tip = p[i][N - 1];
            boolean fast = tip.distanceTo(old[i][N - 1]) > 0.5;
            trailOn[i] = reinforced && fast;
            System.arraycopy(trail[i], 0, trail[i], 1, trail[i].length - 1);
            trail[i][0] = tip;
            if (reinforced && fast && w.random.nextFloat() < 0.5f) {
                w.addParticle(ParticleTypes.ELECTRIC_SPARK, tip.x, tip.y, tip.z, 0, 0, 0);
            }
            spin[i] += (float) (tip.distanceTo(old[i][N - 1]) * 0.4);
        }

        // 서보 소리 (촉수가 크게 움직일 때 가끔)
        if (deployed && now - lastServo > 18) {
            double move = 0;
            for (int i = 0; i < T; i++) move += p[i][N - 1].distanceTo(old[i][N - 1]);
            if (move > 1.2) {
                lastServo = now;
                w.playSound(pos.x, pos.y + 1, pos.z, KrakenSounds.SERVO, SoundCategory.PLAYERS, 0.25f, 0.85f + w.random.nextFloat() * 0.3f, false);
            }
        }
    }

    private Vec3d idleUpper(AbstractClientPlayerEntity pl, int i, Vec3d base, Vec3d right, Vec3d fwd, long now) {
        float t = (now + i * 37) * 0.035f;
        Vec3d look = pl.getRotationVec(1f);
        Vec3d flat = new Vec3d(look.x, 0, look.z);
        flat = flat.lengthSquared() < 1.0E-4 ? fwd : flat.normalize();
        return pl.getPos().add(0, 2.5 + 0.25 * MathHelper.sin(t), 0)
                .add(right.multiply(side(i) * (1.45 + 0.2 * MathHelper.cos(t * 1.3f))))
                .add(flat.multiply(0.9 + 0.25 * MathHelper.sin(t * 0.7f)));
    }

    // ── 짚기 ──

    private static Vec3d groundBelow(ClientWorld w, Vec3d at, double depth) {
        BlockHitResult h = w.raycast(new RaycastContext(at.add(0, 0.5, 0), at.add(0, -depth, 0), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE,
                MinecraftClient.getInstance().player));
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

    private Vec3d legOnGround(ClientWorld w, AbstractClientPlayerEntity pl, int i, Vec3d right, Vec3d fwd, long now, boolean hover) {
        Vec3d vel = pl.getVelocity();
        Vec3d lead = new Vec3d(vel.x, 0, vel.z).multiply(hover ? 6 : 4);
        double lat = hover ? 1.8 : 1.45, fa = hover ? 1.2 : 0.6;
        double fore = upper(i) ? fa : -fa * 0.6;
        Vec3d desired = pl.getPos().add(right.multiply(lat * side(i))).add(fwd.multiply(fore)).add(lead);
        BlockHitResult h = w.raycast(new RaycastContext(desired.add(0, 2.2, 0), desired.add(0, -KrakenConfig.HOVER_PROBE - 0.5, 0),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, pl));
        if (h.getType() != HitResult.Type.BLOCK) {
            plant[i] = null;
            return null;
        }
        return step(w, i, h.getPos(), h.getSide(), now, hover ? 1.7 : 1.3);
    }

    private Vec3d legOnWall(ClientWorld w, AbstractClientPlayerEntity pl, int i, BlockHitResult wall, Vec3d right, long now) {
        Vec3d n = Vec3d.of(wall.getSide().getVector());
        Vec3d wr = new Vec3d(-n.z, 0, n.x);
        double lat = (upper(i) ? 0.95 : 1.15) * side(i);
        double h = upper(i) ? 2.0 : 0.3;
        Vec3d desired = new Vec3d(pl.getX(), pl.getY() + h, pl.getZ()).add(wr.multiply(lat)).add(pl.getVelocity().multiply(0, 4, 0));
        BlockHitResult hit = w.raycast(new RaycastContext(desired.add(n.multiply(1.2)), desired.subtract(n.multiply(2.5)),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, pl));
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        return step(w, i, hit.getPos(), hit.getSide(), now, 1.1);
    }

    /** 짚은 자리가 너무 멀어지면 대각선 짝과 번갈아 한 발씩 옮긴다 (4틱, 위로 들어 올렸다 내려 박음) */
    private Vec3d step(ClientWorld w, int i, Vec3d to, Direction side, long now, double threshold) {
        Vec3d sink = to.subtract(Vec3d.of(side.getVector()).multiply(0.12));
        if (stepping[i]) {
            double s = (now - stepStart[i]) / 4.0;
            if (s >= 1) {
                stepping[i] = false;
                plant[i] = stepTo[i];
                plantSide[i] = side;
                onPlant(w, plant[i], side);
                return plant[i];
            }
            Vec3d lift = Vec3d.of(side.getVector()).multiply(Math.sin(Math.PI * s) * 0.9);
            return stepFrom[i].lerp(stepTo[i], s).add(lift);
        }
        if (plant[i] == null) {
            plant[i] = sink;
            plantSide[i] = side;
            stepFrom[i] = p[i][N - 1];
            stepTo[i] = sink;
            stepStart[i] = now;
            stepping[i] = true;
            return stepFrom[i];
        }
        int partner = i ^ 3;   // 대각선 짝: 0↔3, 1↔2
        boolean otherPairStepping = stepping[i ^ 1] || stepping[i ^ 2];
        if (plant[i].distanceTo(sink) > threshold && !otherPairStepping) {
            stepFrom[i] = plant[i];
            stepTo[i] = sink;
            stepStart[i] = now;
            stepping[i] = true;
            if (plant[partner] != null && !stepping[partner] && plant[partner].distanceTo(sink) > 0) {
                // 짝도 같이 들어 올림 (대각선 보행)
                stepping[partner] = false;
            }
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

    private void rigid(int i, Vec3d base, Vec3d bdir) {
        Vec3d[] q = p[i], o = old[i], l = last[i];
        Vec3d down = new Vec3d(0, -1, 0);
        Vec3d d = bdir;
        Vec3d at = base;
        double L = segLen(0);
        for (int j = 0; j < N; j++) {
            l[j] = q[j];
            if (j > 0) {
                d = d.add(down.multiply(0.06)).normalize();
                at = at.add(d.multiply(L));
            }
            q[j] = at;
            o[j] = at;
        }
    }

    // ── Verlet ──

    private void simulate(ClientWorld w, int i, Vec3d base, Vec3d bdir, Vec3d target, double k, boolean pin, double arch, Vec3d up) {
        Vec3d[] q = p[i], o = old[i], l = last[i];
        for (int j = 0; j < N; j++) l[j] = q[j];
        // 적분
        for (int j = 3; j < N; j++) {
            Vec3d v = q[j].subtract(o[j]).multiply(0.88);
            o[j] = q[j];
            q[j] = q[j].add(v).add(0, -0.012, 0);
        }
        // 뿌리 고정
        double L0 = segLen(0);
        for (int j = 0; j < 3; j++) {
            q[j] = base.add(bdir.multiply(L0 * j));
            o[j] = q[j];
        }
        // 끝 목표 (닿을 수 없을 만큼 멀면 고정하지 않고 세게 당김)
        double total = totalLen();
        boolean reachable = base.distanceTo(target) < total * 0.97;
        boolean hardPin = pin && reachable;
        if (hardPin) {
            q[N - 1] = target;
        } else {
            q[N - 1] = q[N - 1].add(target.subtract(q[N - 1]).multiply(k));
        }
        // 아치: 가운데 마디를 위로
        int g = (int) (N * 0.42);
        Vec3d mid = base.lerp(target, 0.42).add(up.multiply(arch * base.distanceTo(target) + 0.3));
        q[g] = q[g].add(mid.subtract(q[g]).multiply(0.07));

        for (int it = 0; it < 10; it++) {
            for (int j = 0; j < N - 1; j++) {
                double wa = j < 3 ? 0 : 1, wb = (j + 1 < 3) || (hardPin && j + 1 == N - 1) ? 0 : 1;
                if (wa + wb == 0) continue;
                Vec3d d = q[j + 1].subtract(q[j]);
                double len = d.length();
                if (len < 1.0E-6) continue;
                double diff = (len - segLen(j)) / len;
                Vec3d corr = d.multiply(diff / (wa + wb));
                if (wa > 0) q[j] = q[j].add(corr.multiply(wa));
                if (wb > 0) q[j + 1] = q[j + 1].subtract(corr.multiply(wb));
            }
            // 굽힘 제한
            for (int j = 1; j < N - 2; j++) {
                Vec3d a = q[j], c = q[j + 2];
                Vec3d d = c.subtract(a);
                double len = d.length();
                double min = segLen(j) * 1.82;
                if (len < min && len > 1.0E-6) {
                    Vec3d push = d.multiply((min - len) / len * 0.5);
                    boolean fa = j < 3, fc = (j + 2 < 3) || (hardPin && j + 2 == N - 1);
                    if (!fa) q[j] = q[j].subtract(push.multiply(fc ? 2 : 1));
                    if (!fc) q[j + 2] = q[j + 2].add(push.multiply(fa ? 2 : 1));
                }
            }
        }
        // 블록 속으로 파고들지 않게 (짚은 끝 근처는 예외)
        int lim = hardPin ? N - 3 : N;
        for (int j = 3; j < lim; j += 2) {
            BlockPos bp = BlockPos.ofFloored(q[j]);
            if (w.getBlockState(bp).isSolidBlock(w, bp)) q[j] = o[j];
        }
    }

    // ── 렌더 보간 ──

    public Vec3d node(int i, int j, float td) {
        return last[i][j].lerp(p[i][j], td);
    }

    public float clawOpen(int i, float td) {
        return MathHelper.lerp(td, clawPrev[i], claw[i]);
    }
}
