package net.speedster.logic;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import net.speedster.SpeedsterConfig;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 누가 블리츠 모드인지 (서버·클라이언트 각각) + 어떤 엔티티가 시간이 멈춰야 하는지 판정.
 * 같은 JVM(싱글)에서 서버·클라이언트가 섞이지 않도록 집합을 따로 둔다.
 */
public final class BlitzState {
    private BlitzState() {}

    public static final Set<UUID> SERVER_ACTIVE = ConcurrentHashMap.newKeySet();
    public static final Set<Integer> SERVER_CARRIED = ConcurrentHashMap.newKeySet();
    public static final Set<Integer> CLIENT_ACTIVE = ConcurrentHashMap.newKeySet();
    public static final Set<Integer> CLIENT_POWER = ConcurrentHashMap.newKeySet();
    public static final Set<Integer> CLIENT_CARRIED = ConcurrentHashMap.newKeySet();

    public static boolean isActive(PlayerEntity p) {
        return p.getWorld().isClient ? CLIENT_ACTIVE.contains(p.getId()) : SERVER_ACTIVE.contains(p.getUuid());
    }

    public static boolean hasPower(PlayerEntity p) {
        if (p.getWorld().isClient) return CLIENT_POWER.contains(p.getId());
        return p instanceof SpeedsterHolder h && h.hero$isSpeedster();
    }

    private static boolean anyActive(World w) {
        return w.isClient ? !CLIENT_ACTIVE.isEmpty() : !SERVER_ACTIVE.isEmpty();
    }

    /**
     * 이 엔티티가 이번 틱을 건너뛰어야 하나 (= 블리츠 중인 플레이어 반경 안에서 시간이 거의 멈춤).
     * 플레이어, 들고 있는 대상, 이 모드의 연출용 엔티티(그래플 줄·충격파·포탈 등)는 멈추지 않는다.
     */
    public static boolean frozen(World w, Entity e) {
        if (!anyActive(w) || e instanceof PlayerEntity) return false;
        if ((w.getTime() + e.getId()) % SpeedsterConfig.SLOW_DIV == 0) return false;
        if ((w.isClient ? CLIENT_CARRIED : SERVER_CARRIED).contains(e.getId())) return false;
        Identifier type = Registries.ENTITY_TYPE.getId(e.getType());
        if ("hero_arsenal".equals(type.getNamespace()) && !"combat_web".equals(type.getPath())) return false;
        double r2 = SpeedsterConfig.RADIUS * SpeedsterConfig.RADIUS;
        for (PlayerEntity p : w.getPlayers()) {
            if (isActive(p) && p.squaredDistanceTo(e) < r2) return true;
        }
        return false;
    }

    /** 이 위치 근처에 블리츠 중인 플레이어가 있나 */
    public static boolean near(World w, net.minecraft.util.math.Vec3d at, double radius) {
        if (!anyActive(w)) return false;
        for (PlayerEntity p : w.getPlayers()) if (isActive(p) && p.getPos().squaredDistanceTo(at) < radius * radius) return true;
        return false;
    }
}
