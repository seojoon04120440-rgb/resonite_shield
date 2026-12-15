package net.tempestmaul.registry;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.tempestmaul.TempestMaulMod;

public final class MaulSounds {
    private MaulSounds() {}

    public static final SoundEvent THROW = register("maul.throw");
    public static final SoundEvent SPIN = register("maul.spin");
    public static final SoundEvent HIT = register("maul.hit");
    public static final SoundEvent SMASH = register("maul.smash");
    public static final SoundEvent RETURN = register("maul.return");
    public static final SoundEvent CATCH = register("maul.catch");
    public static final SoundEvent PLANT = register("maul.plant");
    public static final SoundEvent RECALL = register("maul.recall");
    public static final SoundEvent THUNDER = register("maul.thunder");
    public static final SoundEvent CHAIN = register("maul.chain");
    public static final SoundEvent FLY_START = register("maul.fly_start");
    public static final SoundEvent FLY_LOOP = register("maul.fly_loop");
    public static final SoundEvent SLAM = register("maul.slam");
    public static final SoundEvent UNWORTHY = register("maul.unworthy");
    public static final SoundEvent IMPRINT = register("maul.imprint");

    private static SoundEvent register(String name) {
        Identifier id = TempestMaulMod.id(name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static void init() {
    }
}
