package net.skyhawk.logic;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.Vec3d;
import net.skyhawk.entity.WingmanDroneEntity;
import net.skyhawk.item.DroneItem;
import net.skyhawk.registry.SkyhawkSounds;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 주인 한 명당 드론 하나. 띄우기/불러들이기 전환. */
public final class DroneLogic {
    private DroneLogic() {}

    private static final Map<UUID, WingmanDroneEntity> ACTIVE = new HashMap<>();

    public static WingmanDroneEntity active(PlayerEntity p) {
        WingmanDroneEntity d = ACTIVE.get(p.getUuid());
        if (d != null && (d.isRemoved() || d.getWorld() != p.getWorld())) {
            ACTIVE.remove(p.getUuid());
            if (!d.isRemoved()) d.discard();
            return null;
        }
        return d;
    }

    public static boolean hasDroneItem(PlayerEntity p) {
        for (int i = 0; i < p.getInventory().size(); i++) if (DroneItem.isDrone(p.getInventory().getStack(i))) return true;
        return false;
    }

    public static void toggle(ServerPlayerEntity p) {
        WingmanDroneEntity d = active(p);
        if (d != null) {
            if (d.isRecalling()) return;
            d.recall();
            p.getWorld().playSound(null, d.getX(), d.getY(), d.getZ(), SkyhawkSounds.DRONE_RECALL, SoundCategory.PLAYERS, 0.8f, 1.0f);
            return;
        }
        ServerWorld w = (ServerWorld) p.getWorld();
        WingmanDroneEntity e = new WingmanDroneEntity(w, p);
        // 등 팩에서 튀어나와 어깨 위로
        Vec3d back = Vec3d.fromPolar(0, p.getBodyYaw()).multiply(-0.45);
        e.refreshPositionAndAngles(p.getX() + back.x, p.getY() + 1.35, p.getZ() + back.z, p.getBodyYaw(), 0);
        e.setVelocity(back.multiply(0.3).add(0, 0.35, 0));
        w.spawnEntity(e);
        ACTIVE.put(p.getUuid(), e);
        w.playSound(null, e.getX(), e.getY(), e.getZ(), SkyhawkSounds.DRONE_LAUNCH, SoundCategory.PLAYERS, 0.9f, 1.0f);
    }

    public static void forget(UUID owner, Entity e) {
        if (ACTIVE.get(owner) == e) ACTIVE.remove(owner);
    }

    public static void recallNow(PlayerEntity p) {
        WingmanDroneEntity d = ACTIVE.remove(p.getUuid());
        if (d != null && !d.isRemoved()) d.discard();
    }
}
