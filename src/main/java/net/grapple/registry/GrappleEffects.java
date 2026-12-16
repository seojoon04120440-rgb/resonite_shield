package net.grapple.registry;

import net.grapple.GrappleMod;
import net.grapple.combat.WebbedEffect;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

public final class GrappleEffects {
    private GrappleEffects() {}

    public static final StatusEffect WEBBED = Registry.register(Registries.STATUS_EFFECT, GrappleMod.id("webbed"),
            new WebbedEffect(0xECEFF4, "6c1f3a52-8f0e-4a5e-9d38-2b1f7e5a9c01"));
    public static final StatusEffect SHOCKED = Registry.register(Registries.STATUS_EFFECT, GrappleMod.id("shocked"),
            new WebbedEffect(0x4FA8FF, "a8d2e4f1-3b6c-4d7e-8f90-1a2b3c4d5e6f"));

    public static void init() {
    }
}
