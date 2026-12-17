package net.speedster.registry;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.speedster.SpeedsterMod;

public final class SpeedsterSounds {
    private SpeedsterSounds() {}

    public static final SoundEvent INJECT = register("speedster.inject");
    public static final SoundEvent HEARTBEAT = register("speedster.heartbeat");
    public static final SoundEvent AWAKEN = register("speedster.awaken");
    public static final SoundEvent BLITZ_ON = register("speedster.blitz_on");
    public static final SoundEvent BLITZ_OFF = register("speedster.blitz_off");
    public static final SoundEvent WIND = register("speedster.wind");
    public static final SoundEvent HIT_MARK = register("speedster.hit_mark");
    public static final SoundEvent IMPACT_BURST = register("speedster.impact_burst");
    public static final SoundEvent DEFLECT = register("speedster.deflect");
    public static final SoundEvent CATCH = register("speedster.catch");
    public static final SoundEvent WHOOSH = register("speedster.whoosh");
    public static final SoundEvent GOGGLES = register("speedster.goggles");

    private static SoundEvent register(String name) {
        Identifier id = SpeedsterMod.id(name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static void init() {
    }
}
