package net.orbitbands.registry;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.orbitbands.OrbitBandsMod;

public final class ModSounds {
    private ModSounds() {}

    public static final SoundEvent RING_FIRE = register("ring.fire");
    public static final SoundEvent RING_HIT = register("ring.hit");
    public static final SoundEvent RING_FLY = register("ring.fly");
    public static final SoundEvent RING_RETURN = register("ring.return");
    public static final SoundEvent WHIP_CRACK = register("whip.crack");
    public static final SoundEvent WHIP_LATCH = register("whip.latch");
    public static final SoundEvent GRAPPLE_ZIP = register("grapple.zip");
    public static final SoundEvent AIR_STEP = register("air_step");
    public static final SoundEvent GUARD_HUM = register("guard.hum");
    public static final SoundEvent GUARD_DEFLECT = register("guard.deflect");
    public static final SoundEvent GUARD_BLOCK = register("guard.block");
    public static final SoundEvent FORM_SWITCH = register("form.switch");
    public static final SoundEvent TINT_SWITCH = register("tint.switch");
    public static final SoundEvent VOLLEY_CHARGE = register("volley.charge");
    public static final SoundEvent VOLLEY_FIRE = register("volley.fire");
    public static final SoundEvent SHOCKWAVE = register("shockwave");
    // 푸른빛 (뇌광)
    public static final SoundEvent LASH = register("lash");
    public static final SoundEvent DOME = register("dome");
    public static final SoundEvent SLAM = register("slam");
    public static final SoundEvent PUNCH = register("punch");

    private static SoundEvent register(String name) {
        Identifier id = OrbitBandsMod.id(name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static void init() {
    }
}
