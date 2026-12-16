package net.grapple.registry;

import net.grapple.GrappleMod;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

public final class GrappleSounds {
    private GrappleSounds() {}

    public static final SoundEvent FIRE = register("cuffs.fire");
    public static final SoundEvent ATTACH = register("cuffs.attach");
    public static final SoundEvent REEL = register("cuffs.reel");
    public static final SoundEvent RELEASE = register("cuffs.release");
    public static final SoundEvent SLING_CHARGE = register("cuffs.sling_charge");
    public static final SoundEvent SLING_LAUNCH = register("cuffs.sling_launch");
    public static final SoundEvent ZIP = register("cuffs.zip");
    public static final SoundEvent BIND = register("cuffs.bind");
    public static final SoundEvent YANK = register("cuffs.yank");
    public static final SoundEvent FINISHER = register("cuffs.finisher");
    public static final SoundEvent COMBO = register("cuffs.combo");
    public static final SoundEvent MISS = register("cuffs.miss");
    public static final SoundEvent KICK = register("cuffs.kick");
    public static final SoundEvent MODE_SWITCH = register("cuffs.mode_switch");
    public static final SoundEvent TASER = register("cuffs.taser");
    public static final SoundEvent GRENADE_BURST = register("cuffs.grenade_burst");

    private static SoundEvent register(String name) {
        Identifier id = GrappleMod.id(name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static void init() {
    }
}
