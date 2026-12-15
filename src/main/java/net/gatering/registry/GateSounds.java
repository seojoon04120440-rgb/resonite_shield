package net.gatering.registry;

import net.gatering.GateRingMod;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

public final class GateSounds {
    private GateSounds() {}

    public static final SoundEvent SPARK = register("gate.spark");
    public static final SoundEvent OPEN = register("gate.open");
    public static final SoundEvent CUT = register("gate.cut");
    public static final SoundEvent SLICE = register("gate.slice");
    public static final SoundEvent WARP = register("gate.warp");
    public static final SoundEvent REFLECT = register("gate.reflect");
    public static final SoundEvent ENGRAVE = register("gate.engrave");
    public static final SoundEvent CLOSE = register("gate.close");

    private static SoundEvent register(String name) {
        Identifier id = GateRingMod.id(name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static void init() {
    }
}
