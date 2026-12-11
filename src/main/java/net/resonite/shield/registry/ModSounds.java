package net.resonite.shield.registry;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.resonite.shield.ResoniteShieldMod;

public final class ModSounds {
    private ModSounds() {}

    public static final SoundEvent SHIELD_BLOCK = register("shield.block");
    public static final SoundEvent SHIELD_THROW = register("shield.throw");
    public static final SoundEvent SHIELD_FLY = register("shield.fly");
    public static final SoundEvent SHIELD_RICOCHET = register("shield.ricochet");
    public static final SoundEvent SHIELD_IMPACT = register("shield.impact");
    public static final SoundEvent SHIELD_RECALL = register("shield.recall");
    public static final SoundEvent SHIELD_CATCH = register("shield.catch");
    public static final SoundEvent SHIELD_PERFECT_CATCH = register("shield.perfect_catch");
    public static final SoundEvent SHIELD_BASH = register("shield.bash");
    public static final SoundEvent SHIELD_LAND = register("shield.land");

    private static SoundEvent register(String name) {
        Identifier id = ResoniteShieldMod.id(name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static void init() {
        // 클래스 로딩으로 등록된다.
    }
}
