package net.skyhawk.registry;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.skyhawk.SkyhawkMod;

public final class SkyhawkSounds {
    private SkyhawkSounds() {}

    public static final SoundEvent DEPLOY = register("skyhawk.deploy");
    public static final SoundEvent FOLD = register("skyhawk.fold");
    public static final SoundEvent JET_LOOP = register("skyhawk.jet_loop");
    public static final SoundEvent WIND_LOOP = register("skyhawk.wind_loop");
    public static final SoundEvent BOOST = register("skyhawk.boost");
    public static final SoundEvent HOP = register("skyhawk.hop");
    public static final SoundEvent SLAM = register("skyhawk.slam");
    public static final SoundEvent GUARD_HIT = register("skyhawk.guard_hit");
    public static final SoundEvent GUARD_ON = register("skyhawk.guard_on");
    public static final SoundEvent SHOT = register("skyhawk.shot");
    public static final SoundEvent OVERHEAT = register("skyhawk.overheat");
    public static final SoundEvent DRONE_LAUNCH = register("skyhawk.drone_launch");
    public static final SoundEvent DRONE_RECALL = register("skyhawk.drone_recall");
    public static final SoundEvent DRONE_PULSE = register("skyhawk.drone_pulse");
    public static final SoundEvent DRONE_HUM = register("skyhawk.drone_hum");
    public static final SoundEvent EQUIP = register("skyhawk.equip");

    private static SoundEvent register(String name) {
        Identifier id = SkyhawkMod.id(name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static void init() {
    }
}
