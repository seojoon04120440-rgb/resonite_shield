package net.tremor.registry;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.tremor.TremorMod;

public final class TremorSounds {
    private TremorSounds() {}

    public static final SoundEvent METEOR_HUM = register("tremor.meteor_hum");
    public static final SoundEvent EXTRACT_CHARGE = register("tremor.extract_charge");
    public static final SoundEvent EXTRACT_BURST = register("tremor.extract_burst");
    public static final SoundEvent BLAST = register("tremor.blast");
    public static final SoundEvent CHARGE = register("tremor.charge");
    public static final SoundEvent MEGA = register("tremor.mega");
    public static final SoundEvent RECOIL = register("tremor.recoil");
    public static final SoundEvent PUNCH = register("tremor.punch");
    public static final SoundEvent SLAM = register("tremor.slam");

    private static SoundEvent register(String name) {
        Identifier id = TremorMod.id(name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static void init() {
    }
}
