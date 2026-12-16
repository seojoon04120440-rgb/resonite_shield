package net.kraken.client.sim;

import net.kraken.item.KrakenRigItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/** 리그를 든 플레이어마다 시뮬레이션 하나. 리그를 내려놓으면 지운다. */
public final class RigSims {
    private RigSims() {}

    private static final Map<Integer, RigSim> SIMS = new HashMap<>();

    public static Collection<RigSim> all() {
        return SIMS.values();
    }

    public static RigSim get(int id) {
        return SIMS.get(id);
    }

    public static void tick(MinecraftClient c) {
        if (c.world == null) {
            SIMS.clear();
            return;
        }
        long now = c.world.getTime();
        SIMS.keySet().removeIf(id -> !(c.world.getEntityById(id) instanceof AbstractClientPlayerEntity pl) || KrakenRigItem.held(pl).isEmpty());
        for (AbstractClientPlayerEntity pl : c.world.getPlayers()) {
            if (KrakenRigItem.held(pl).isEmpty() || pl.isSpectator()) continue;
            SIMS.computeIfAbsent(pl.getId(), RigSim::new).tick(pl, c.world, now);
        }
    }
}
