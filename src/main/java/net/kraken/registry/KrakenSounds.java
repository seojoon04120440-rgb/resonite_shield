package net.kraken.registry;

import net.kraken.KrakenMod;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

public final class KrakenSounds {
    private KrakenSounds() {}

    public static final SoundEvent DEPLOY = register("kraken.deploy");
    public static final SoundEvent RETRACT = register("kraken.retract");
    public static final SoundEvent STEP = register("kraken.step");
    public static final SoundEvent STAB = register("kraken.stab");
    public static final SoundEvent WHIP = register("kraken.whip");
    public static final SoundEvent SLAM = register("kraken.slam");
    public static final SoundEvent GRAB = register("kraken.grab");
    public static final SoundEvent THROW = register("kraken.throw");
    public static final SoundEvent SWEEP = register("kraken.sweep");
    public static final SoundEvent SERVO = register("kraken.servo");
    public static final SoundEvent IMPACT = register("kraken.impact");
    public static final SoundEvent LEAP = register("kraken.leap");
    public static final SoundEvent SPARK = register("kraken.spark");

    private static SoundEvent register(String name) {
        Identifier id = KrakenMod.id(name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static void init() {
    }
}
