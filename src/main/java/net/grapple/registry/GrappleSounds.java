package net.grapple.registry;

import net.grapple.GrappleMod;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

public final class GrappleSounds {
    private GrappleSounds() {}

    public static final SoundEvent FIRE = register("grapple.fire");
    public static final SoundEvent ATTACH = register("grapple.attach");
    public static final SoundEvent REEL = register("grapple.reel");
    public static final SoundEvent RELEASE = register("grapple.release");
    public static final SoundEvent SLING_CHARGE = register("grapple.sling_charge");
    public static final SoundEvent SLING_LAUNCH = register("grapple.sling_launch");
    public static final SoundEvent ZIP = register("grapple.zip");
    public static final SoundEvent BIND = register("grapple.bind");
    public static final SoundEvent YANK = register("grapple.yank");
    public static final SoundEvent FINISHER = register("grapple.finisher");
    public static final SoundEvent COMBO = register("grapple.combo");
    public static final SoundEvent MISS = register("grapple.miss");
    public static final SoundEvent KICK = register("grapple.kick");

    private static SoundEvent register(String name) {
        Identifier id = GrappleMod.id(name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static void init() {
    }
}
