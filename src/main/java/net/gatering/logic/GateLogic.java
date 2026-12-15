package net.gatering.logic;

import net.fabricmc.fabric.api.dimension.v1.FabricDimensions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.gatering.GateConfig;
import net.gatering.entity.PortalEntity;
import net.gatering.item.GateRingItem;
import net.gatering.network.GateNet;
import net.gatering.registry.GateSounds;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ExplosiveProjectileEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.TeleportTarget;
import net.minecraft.world.World;
import net.tempestmaul.logic.Lightning;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 관문 반지 서버 동작: 포털 배치·릴레이 연결·통과(속도 보존 변환)·절단·깎기·카운터 셔터·스텝 워프·웨이포인트.
 */
public final class GateLogic {
    private GateLogic() {}

    public static final int ACTION_CUT = 0;
    public static final int ACTION_STEP = 1;
    public static final int ACTION_SHUTTER = 2;

    public static final int WP_SAVE = 0, WP_RENAME = 1, WP_DELETE = 2, WP_OPEN = 3, WP_OPEN_COORDS = 4;

    private static final float[] GOLD = {1.0f, 0.62f, 0.12f};
    private static final Map<UUID, List<PortalEntity>> CHAINS = new HashMap<>();
    private static final Map<Integer, Long> COOLDOWN = new HashMap<>();
    private static final Map<LivingEntity, Integer> BLEED = new HashMap<>();
    private static final Map<UUID, Long> LAST_CUT = new HashMap<>(), LAST_STEP = new HashMap<>(), LAST_SHUTTER = new HashMap<>();
    private static long serverTime;

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(GateLogic::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> closeAll(h.player, false));
    }

    // ───────────────────────── 공용 ─────────────────────────

    private static PlayerEntity ownerOf(PortalEntity p) {
        if (p.owner == null || !(p.getWorld() instanceof ServerWorld sw)) return null;
        return sw.getServer().getPlayerManager().getPlayer(p.owner);
    }

    private static boolean ready(Map<UUID, Long> map, PlayerEntity p, int interval) {
        long now = p.getWorld().getTime();
        Long last = map.get(p.getUuid());
        if (last != null && now - last < interval && now >= last) return false;
        map.put(p.getUuid(), now);
        return true;
    }

    /** 시선 끝: 블록이면 그 면(조금 띄워서), 허공이면 AIR_DISTANCE 앞. [중심, 법선] */
    public static Vec3d[] aim(PlayerEntity p, double range) {
        Vec3d eye = p.getEyePos();
        Vec3d look = p.getRotationVec(1f);
        BlockHitResult hit = p.getWorld().raycast(new RaycastContext(eye, eye.add(look.multiply(range)),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
        if (hit.getType() == HitResult.Type.BLOCK) {
            Vec3d n = Vec3d.of(hit.getSide().getVector());
            Vec3d c = hit.getPos().add(n.multiply(0.06));
            // 벽에 열면 원판 아래쪽이 땅에 닿도록 조금 올려 걸어 들어갈 수 있게
            if (Math.abs(n.y) < 0.5) c = c.add(0, 0.25, 0);
            return new Vec3d[]{c, n};
        }
        return new Vec3d[]{eye.add(look.multiply(GateConfig.AIR_DISTANCE)), look.multiply(-1)};
    }

    public static boolean onCooldown(Entity e) {
        Long until = COOLDOWN.get(e.getId());
        return until != null && serverTime < until;
    }

    private static void spark(ServerWorld w, Vec3d c, int n, double spread) {
        w.spawnParticles(ParticleTypes.SMALL_FLAME, c.x, c.y, c.z, n, spread, spread, spread, 0.08);
        w.spawnParticles(ParticleTypes.WAX_OFF, c.x, c.y, c.z, n / 2, spread, spread, spread, 0.4);
    }

    // ───────────────────────── 전투 포털 + 릴레이 ─────────────────────────

    public static void placePortal(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Vec3d[] a = aim(p, GateConfig.PLACE_RANGE);
        List<PortalEntity> chain = CHAINS.computeIfAbsent(p.getUuid(), k -> new ArrayList<>());
        chain.removeIf(e -> e.isRemoved() || e.isClosing() || e.getWorld() != w);
        while (chain.size() >= GateConfig.MAX_PORTALS) chain.remove(0).beginClose();
        PortalEntity portal = PortalEntity.create(w, PortalEntity.PAIR, a[0], a[1], GateConfig.PORTAL_RADIUS, GateConfig.PORTAL_LIFE, p.getUuid());
        w.spawnEntity(portal);
        chain.add(portal);
        relink(chain);
        w.playSound(null, a[0].x, a[0].y, a[0].z, GateSounds.OPEN, SoundCategory.PLAYERS, 1.0f, 0.95f + w.random.nextFloat() * 0.1f);
        w.playSound(null, p.getX(), p.getY(), p.getZ(), GateSounds.SPARK, SoundCategory.PLAYERS, 0.7f, 1.0f);
        GateNet.broadcastAnimation(p, GateNet.ANIM_DRAW);
    }

    /** 둘이면 서로, 셋 이상이면 P1→P2→…→Pn→P1. 하나뿐이면 기다림(빈 원). */
    private static void relink(List<PortalEntity> chain) {
        int n = chain.size();
        for (int i = 0; i < n; i++) {
            PortalEntity e = chain.get(i);
            e.setIndex(i + 1);
            e.partner = n >= 2 ? chain.get((i + 1) % n) : null;
            e.setLinked(e.partner != null);
        }
    }

    public static void untrack(PortalEntity portal) {
        if (portal.owner == null) return;
        List<PortalEntity> chain = CHAINS.get(portal.owner);
        if (chain != null && chain.remove(portal)) relink(chain);
    }

    public static void closeAll(PlayerEntity p, boolean sound) {
        List<PortalEntity> chain = CHAINS.remove(p.getUuid());
        if (chain == null || chain.isEmpty()) return;
        for (PortalEntity e : new ArrayList<>(chain)) e.beginClose();
        if (sound && p instanceof ServerPlayerEntity sp) {
            sp.getServerWorld().playSound(null, p.getX(), p.getY(), p.getZ(), GateSounds.CLOSE, SoundCategory.PLAYERS, 1.0f, 1.0f);
            GateNet.broadcastAnimation(sp, GateNet.ANIM_CLOSE);
        }
    }

    // ───────────────────────── 통과 (속도·방향 보존 변환) ─────────────────────────

    /**
     * from 의 앞면(또는 뒷면)으로 들어간 엔티티를 to 의 앞면으로 내보낸다.
     * 들어간 속도를 from 기준 좌표(오른쪽·위·법선)로 풀어 to 기준으로 다시 짠다 → 속력과 비스듬한 각도가 그대로 이어진다.
     */
    public static void transfer(Entity e, PortalEntity from, PortalEntity to, boolean fromFront) {
        if (!(e.getWorld() instanceof ServerWorld w) || to.getWorld() != w) return;
        Vec3d na = from.getNormal(), nb = to.getNormal();
        Vec3d[] ba = PortalEntity.basis(na), bb = PortalEntity.basis(nb);
        double s = fromFront ? -1 : 1;   // 앞면으로 들어가면 좌우가 거울처럼 뒤집힌다

        Vec3d rel = e.getBoundingBox().getCenter().subtract(from.getPos());
        double lx = rel.dotProduct(ba[0]), ly = rel.dotProduct(ba[1]);
        double scale = Math.min(1.0, to.getRadius() / Math.max(0.01, from.getRadius()));
        Vec3d outCenter = to.getPos().add(bb[0].multiply(s * lx * scale)).add(bb[1].multiply(ly * scale))
                .add(nb.multiply(0.15 + e.getWidth() * 0.5));
        if (nb.y > 0.7) outCenter = outCenter.add(0, e.getHeight() * 0.5, 0);
        if (nb.y < -0.7) outCenter = outCenter.subtract(0, e.getHeight() * 0.5, 0);
        Vec3d feet = outCenter.subtract(0, e.getHeight() * 0.5, 0);

        Vec3d v = mapDir(e.getVelocity(), ba, na, bb, nb, s);
        double along = v.dotProduct(nb);
        if (along < GateConfig.EXIT_MIN_SPEED) v = v.add(nb.multiply(GateConfig.EXIT_MIN_SPEED - along));
        Vec3d look = mapDir(e.getRotationVec(1f), ba, na, bb, nb, s);
        float yaw = (float) (MathHelper.atan2(-look.x, look.z) * MathHelper.DEGREES_PER_RADIAN);
        float pitch = (float) (-Math.asin(MathHelper.clamp(look.y, -1, 1)) * MathHelper.DEGREES_PER_RADIAN);

        if (from.getKind() == PortalEntity.SHUTTER) v = redirectShutter(e, from, to, v);

        moveEntity(e, w, feet, v, yaw, pitch);
        to.forget(e);
        COOLDOWN.put(e.getId(), serverTime + GateConfig.TRANSFER_COOLDOWN);
        spark(w, from.getPos(), 10, 0.4);
        spark(w, to.getPos(), 14, 0.4);
        w.playSound(null, to.getX(), to.getY(), to.getZ(), from.getKind() == PortalEntity.SHUTTER ? GateSounds.REFLECT : GateSounds.WARP,
                SoundCategory.PLAYERS, 0.9f, 1.0f + w.random.nextFloat() * 0.15f);
    }

    /** 방향 벡터를 입구 포털 좌표계 → 출구 포털 좌표계로. 법선 성분은 "들어가는 쪽 → 나오는 쪽"으로 뒤집는다. */
    private static Vec3d mapDir(Vec3d v, Vec3d[] ba, Vec3d na, Vec3d[] bb, Vec3d nb, double s) {
        double x = v.dotProduct(ba[0]), y = v.dotProduct(ba[1]), z = v.dotProduct(na);
        return bb[0].multiply(s * x).add(bb[1].multiply(y)).add(nb.multiply(s * z));
    }

    private static void moveEntity(Entity e, ServerWorld w, Vec3d feet, Vec3d v, float yaw, float pitch) {
        if (e instanceof ServerPlayerEntity sp) {
            sp.networkHandler.requestTeleport(feet.x, feet.y, feet.z, yaw, pitch);
        } else {
            e.refreshPositionAndAngles(feet.x, feet.y, feet.z, yaw, pitch);
            e.setHeadYaw(yaw);
        }
        e.setVelocity(v);
        e.velocityModified = true;
        e.fallDistance = 0f;
        if (e instanceof ExplosiveProjectileEntity ex && v.lengthSquared() > 1.0E-6) {
            Vec3d pw = v.normalize().multiply(0.1);
            ex.powerX = pw.x;
            ex.powerY = pw.y;
            ex.powerZ = pw.z;
        }
    }

    // ───────────────────────── 웨이포인트 관문 ─────────────────────────

    public static void transferToWaypoint(Entity e, PortalEntity gate) {
        if (!(e.getWorld() instanceof ServerWorld w) || gate.destPos == null || gate.destWorld == null) return;
        ServerWorld dest = w.getServer().getWorld(gate.destWorld);
        if (dest == null) return;
        Vec3d pos = gate.destPos;
        Vec3d fwd = Vec3d.fromPolar(0, gate.destYaw);
        COOLDOWN.put(e.getId(), serverTime + 20);
        spark(w, gate.getPos(), 20, 0.5);
        w.playSound(null, gate.getX(), gate.getY(), gate.getZ(), GateSounds.WARP, SoundCategory.PLAYERS, 1.0f, 0.9f);
        Vec3d vel = fwd.multiply(Math.max(0.15, e.getVelocity().horizontalLength()));
        if (dest == w) {
            moveEntity(e, w, pos, vel, gate.destYaw, gate.destPitch);
        } else {
            FabricDimensions.teleport(e, dest, new TeleportTarget(pos, vel, gate.destYaw, gate.destPitch));
        }
        // 도착지에 잠깐 열리는 출구
        PortalEntity exit = PortalEntity.create(dest, PortalEntity.GATE_EXIT, pos.add(0, 1.1, 0).subtract(fwd.multiply(0.6)), fwd,
                GateConfig.GATE_RADIUS, 40, gate.owner);
        dest.spawnEntity(exit);
        dest.playSound(null, pos.x, pos.y, pos.z, GateSounds.WARP, SoundCategory.PLAYERS, 1.0f, 1.1f);
    }

    private static void openGate(ServerPlayerEntity p, RegistryKey<World> dim, Vec3d pos, float yaw, float pitch) {
        ServerWorld w = p.getServerWorld();
        Vec3d look = p.getRotationVec(1f);
        Vec3d flat = new Vec3d(look.x, 0, look.z);
        flat = flat.lengthSquared() < 1.0E-4 ? new Vec3d(0, 0, 1) : flat.normalize();
        Vec3d c = p.getPos().add(flat.multiply(2.6)).add(0, 1.15, 0);
        PortalEntity gate = PortalEntity.create(w, PortalEntity.GATE, c, flat.multiply(-1), GateConfig.GATE_RADIUS, GateConfig.GATE_LIFE, p.getUuid());
        gate.destWorld = dim;
        gate.destPos = pos;
        gate.destYaw = yaw;
        gate.destPitch = pitch;
        gate.setLinked(true);
        w.spawnEntity(gate);
        w.playSound(null, c.x, c.y, c.z, GateSounds.OPEN, SoundCategory.PLAYERS, 1.2f, 0.85f);
        GateNet.broadcastAnimation(p, GateNet.ANIM_GATE);
    }

    public static void waypoint(ServerPlayerEntity p, int op, int slot, String name, double x, double y, double z) {
        ItemStack ring = GateRingItem.held(p);
        if (ring.isEmpty()) return;
        name = name == null ? "" : name.strip();
        if (name.length() > 24) name = name.substring(0, 24);
        ServerWorld w = p.getServerWorld();
        switch (op) {
            case WP_SAVE -> {
                if (name.isEmpty()) name = Text.translatable("gui.gate_ring.default_name", slot + 1).getString();
                GateRingItem.set(ring, slot, new GateRingItem.Waypoint(name, w.getRegistryKey().getValue().toString(),
                        p.getX(), p.getY(), p.getZ(), p.getYaw(), p.getPitch()));
                w.playSound(null, p.getX(), p.getY(), p.getZ(), GateSounds.ENGRAVE, SoundCategory.PLAYERS, 1.0f, 1.0f);
                spark(w, p.getPos().add(0, 1, 0), 16, 0.4);
                p.sendMessage(Text.translatable("message.gate_ring.saved", slot + 1, name), true);
            }
            case WP_RENAME -> {
                GateRingItem.Waypoint old = GateRingItem.get(ring, slot);
                if (old == null || name.isEmpty()) return;
                GateRingItem.set(ring, slot, new GateRingItem.Waypoint(name, old.dim(), old.x(), old.y(), old.z(), old.yaw(), old.pitch()));
            }
            case WP_DELETE -> GateRingItem.set(ring, slot, null);
            case WP_OPEN -> {
                GateRingItem.Waypoint wp = GateRingItem.get(ring, slot);
                if (wp == null) return;
                Identifier id = Identifier.tryParse(wp.dim());
                if (id == null) return;
                openGate(p, RegistryKey.of(RegistryKeys.WORLD, id), new Vec3d(wp.x(), wp.y(), wp.z()), wp.yaw(), wp.pitch());
            }
            case WP_OPEN_COORDS -> {
                if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return;
                double lim = w.getWorldBorder().getSize() / 2 - 1;
                x = MathHelper.clamp(x, w.getWorldBorder().getCenterX() - lim, w.getWorldBorder().getCenterX() + lim);
                z = MathHelper.clamp(z, w.getWorldBorder().getCenterZ() - lim, w.getWorldBorder().getCenterZ() + lim);
                y = MathHelper.clamp(y, w.getBottomY() + 1, w.getTopY() - 2);
                openGate(p, w.getRegistryKey(), new Vec3d(x, y, z), p.getYaw(), 0f);
            }
            default -> { }
        }
    }

    // ───────────────────────── 깎기 · 절단 ─────────────────────────

    private static void quickCut(ServerPlayerEntity p) {
        if (!ready(LAST_CUT, p, GateConfig.CUT_INTERVAL)) return;
        ServerWorld w = p.getServerWorld();
        Vec3d look = p.getRotationVec(1f);
        Vec3d c = p.getEyePos().add(look.multiply(GateConfig.CUT_DISTANCE)).add(0, -0.25, 0);
        PortalEntity cut = PortalEntity.create(w, PortalEntity.CUT, c, look.multiply(-1), GateConfig.CUT_RADIUS, GateConfig.CUT_LIFE, p.getUuid());
        w.spawnEntity(cut);
        w.playSound(null, c.x, c.y, c.z, GateSounds.CUT, SoundCategory.PLAYERS, 1.0f, 0.9f + w.random.nextFloat() * 0.2f);
        GateNet.broadcastAnimation(p, GateNet.ANIM_CUT);
    }

    /** 포털이 닫히기 시작할 때: 경계면(원판 두께 안)에 걸린 적을 벤다. */
    public static void onPortalClosing(PortalEntity portal, boolean guillotine) {
        if (!(portal.getWorld() instanceof ServerWorld w)) return;
        w.playSound(null, portal.getX(), portal.getY(), portal.getZ(), GateSounds.CLOSE, SoundCategory.PLAYERS, 0.8f, 1.1f);
        if (!guillotine) return;
        PlayerEntity owner = ownerOf(portal);
        if (owner == null) return;
        Vec3d c = portal.getPos(), n = portal.getNormal();
        double r = portal.getRadius();
        boolean cut = portal.getKind() == PortalEntity.CUT;
        float dmg = cut ? GateConfig.CUT_DAMAGE : GateConfig.GUILLOTINE_DAMAGE;
        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, new Box(c, c).expand(r + 1.5), le -> Lightning.canHurt(le, owner))) {
            Vec3d rel = e.getBoundingBox().getCenter().subtract(c);
            double along = rel.dotProduct(n);
            double slab = e.getWidth() * 0.5 + (cut ? 1.0 : 0.35);
            if (Math.abs(along) > slab) continue;
            Vec3d inPlane = rel.subtract(n.multiply(along));
            if (inPlane.length() > r + e.getWidth() * 0.4) continue;
            e.timeUntilRegen = 0;
            if (e.damage(w.getDamageSources().playerAttack(owner), dmg)) {
                Vec3d push = cut ? n.multiply(-1) : (along >= 0 ? n : n.multiply(-1));
                e.takeKnockback(GateConfig.GUILLOTINE_KNOCKBACK, -push.x, -push.z);
                BLEED.put(e, GateConfig.BLEED_TICKS);
            }
            Vec3d ec = e.getBoundingBox().getCenter();
            w.spawnParticles(new DustParticleEffect(new Vector3f(0.75f, 0.02f, 0.02f), 1.4f), ec.x, ec.y, ec.z, 24, 0.3, 0.4, 0.3, 0);
            w.spawnParticles(ParticleTypes.CRIT, ec.x, ec.y, ec.z, 12, 0.3, 0.3, 0.3, 0.4);
            spark(w, ec, 10, 0.3);
            w.playSound(null, ec.x, ec.y, ec.z, GateSounds.SLICE, SoundCategory.PLAYERS, 1.1f, 0.9f + w.random.nextFloat() * 0.2f);
        }
    }

    // ───────────────────────── 스텝 워프 ─────────────────────────

    private static void step(ServerPlayerEntity p) {
        if (!ready(LAST_STEP, p, GateConfig.STEP_INTERVAL) || p.hasVehicle()) return;
        ServerWorld w = p.getServerWorld();
        Vec3d eye = p.getEyePos();
        Vec3d look = p.getRotationVec(1f);
        BlockHitResult hit = w.raycast(new RaycastContext(eye, eye.add(look.multiply(GateConfig.STEP_RANGE)),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
        double dist = hit.getType() == HitResult.Type.MISS ? GateConfig.STEP_RANGE : Math.max(0, hit.getPos().distanceTo(eye) - 0.8);
        Vec3d feet = null;
        for (double d = dist; d >= 1.0; d -= 0.5) {
            Vec3d f = eye.add(look.multiply(d)).subtract(0, p.getStandingEyeHeight(), 0);
            if (w.isSpaceEmpty(p, p.getBoundingBox().offset(f.subtract(p.getPos())))) {
                feet = f;
                break;
            }
        }
        if (feet == null) return;
        Vec3d from = p.getPos().add(0, 1.0, 0).add(look.multiply(0.6));
        Vec3d to = feet.add(0, 1.0, 0).subtract(look.multiply(0.4));
        w.spawnEntity(PortalEntity.create(w, PortalEntity.STEP, from, look.multiply(-1), 1.05f, 10, p.getUuid()));
        w.spawnEntity(PortalEntity.create(w, PortalEntity.STEP, to, look, 1.05f, 10, p.getUuid()));
        Vec3d v = p.getVelocity();
        p.networkHandler.requestTeleport(feet.x, feet.y, feet.z, p.getYaw(), p.getPitch());
        p.setVelocity(v);
        p.velocityModified = true;
        p.fallDistance = 0f;
        COOLDOWN.put(p.getId(), serverTime + 6);
        w.playSound(null, feet.x, feet.y, feet.z, GateSounds.WARP, SoundCategory.PLAYERS, 0.9f, 1.25f);
        GateNet.broadcastAnimation(p, GateNet.ANIM_STEP);
    }

    // ───────────────────────── 카운터 셔터 ─────────────────────────

    private static void shutter(ServerPlayerEntity p) {
        if (!ready(LAST_SHUTTER, p, GateConfig.SHUTTER_INTERVAL)) return;
        ServerWorld w = p.getServerWorld();
        Vec3d eye = p.getEyePos();
        Vec3d look = p.getRotationVec(1f);
        Vec3d front = eye.add(look.multiply(1.4)).add(0, -0.3, 0);
        // 출구: 바라보는 적의 등 뒤, 없으면 시선 앞 멀리 (앞을 보고 열림)
        Vec3d end = eye.add(look.multiply(GateConfig.SHUTTER_TARGET_RANGE));
        BlockHitResult block = w.raycast(new RaycastContext(eye, end, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
        if (block.getType() != HitResult.Type.MISS) end = block.getPos();
        EntityHitResult eh = ProjectileUtil.raycast(p, eye, end, p.getBoundingBox().stretch(end.subtract(eye)).expand(1.5),
                e -> e instanceof LivingEntity le && Lightning.canHurt(le, p), end.squaredDistanceTo(eye));
        Vec3d exitPos, exitNormal;
        LivingEntity target = null;
        if (eh != null && eh.getEntity() instanceof LivingEntity le) {
            target = le;
            Vec3d tc = le.getBoundingBox().getCenter();
            Vec3d dir = tc.subtract(eye).normalize();
            exitPos = tc.add(dir.multiply(le.getWidth() * 0.5 + 1.8));
            exitNormal = dir.multiply(-1);   // 적의 등을 향해 열림
        } else {
            exitPos = eye.add(look.multiply(Math.min(16, Math.max(4, end.distanceTo(eye) - 1))));
            exitNormal = look;
        }
        PortalEntity in = PortalEntity.create(w, PortalEntity.SHUTTER, front, look.multiply(-1), GateConfig.SHUTTER_RADIUS, GateConfig.SHUTTER_LIFE, p.getUuid());
        PortalEntity out = PortalEntity.create(w, PortalEntity.SHUTTER_EXIT, exitPos, exitNormal, GateConfig.SHUTTER_RADIUS, GateConfig.SHUTTER_LIFE, p.getUuid());
        in.partner = out;
        in.setLinked(true);
        in.shutterTarget = target;
        w.spawnEntity(in);
        w.spawnEntity(out);
        w.playSound(null, front.x, front.y, front.z, GateSounds.OPEN, SoundCategory.PLAYERS, 1.0f, 1.3f);
        GateNet.broadcastAnimation(p, GateNet.ANIM_SHUTTER);
    }

    /** 셔터로 들어온 투사체는 시전자의 것이 되어 대상에게 더 빠르게 되돌아간다. */
    private static Vec3d redirectShutter(Entity e, PortalEntity from, PortalEntity to, Vec3d v) {
        PlayerEntity owner = ownerOf(from);
        double speed = Math.max(0.6, v.length()) * GateConfig.SHUTTER_SPEEDUP;
        Vec3d dir = to.getNormal();
        if (from.shutterTarget != null && from.shutterTarget.isAlive()) {
            dir = from.shutterTarget.getBoundingBox().getCenter().subtract(to.getPos()).normalize();
        }
        if (e instanceof ProjectileEntity proj && owner != null) proj.setOwner(owner);
        return e instanceof ProjectileEntity ? dir.multiply(speed) : v;
    }

    // ───────────────────────── 키 동작 / 매 틱 ─────────────────────────

    public static void handle(ServerPlayerEntity p, int action) {
        if (!p.isAlive() || p.isSpectator() || GateRingItem.held(p).isEmpty()) return;
        switch (action) {
            case ACTION_CUT -> quickCut(p);
            case ACTION_STEP -> step(p);
            case ACTION_SHUTTER -> shutter(p);
            default -> { }
        }
    }

    private static void tick(MinecraftServer server) {
        serverTime = server.getOverworld().getTime();
        if (serverTime % 40 == 0) COOLDOWN.values().removeIf(t -> t < serverTime);
        BLEED.entrySet().removeIf(en -> {
            LivingEntity e = en.getKey();
            int left = en.getValue() - 1;
            if (!e.isAlive() || left <= 0) return true;
            en.setValue(left);
            if (left % 20 == 0 && e.getWorld() instanceof ServerWorld w) {
                e.damage(w.getDamageSources().generic(), GateConfig.BLEED_DAMAGE);
                Vec3d c = e.getBoundingBox().getCenter();
                w.spawnParticles(new DustParticleEffect(new Vector3f(0.6f, 0.0f, 0.0f), 1.1f), c.x, c.y, c.z, 8, 0.25, 0.35, 0.25, 0);
            }
            return false;
        });
    }
}
