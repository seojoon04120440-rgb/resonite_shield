package net.grapple.combat;

import net.grapple.entity.CombatWebProjectileEntity;
import net.grapple.item.GrappleCuffsItem;
import net.grapple.network.GrappleNet;
import net.grapple.registry.GrappleItems;
import net.grapple.registry.GrappleSounds;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;

/** 서버: 모드 순환(R) · 전투 웹 발사(G / 웅크리기+우클릭). 경험치·카트리지 없음, 모드별 짧은 쿨다운만. */
public final class CombatWebLogic {
    private CombatWebLogic() {}

    public static void cycle(ServerPlayerEntity p) {
        ItemStack s = p.getMainHandStack();
        if (!GrappleCuffsItem.isCuffs(s)) return;
        CombatWebMode m = GrappleCuffsItem.getMode(s).next();
        GrappleCuffsItem.setMode(s, m);
        ServerWorld w = p.getServerWorld();
        w.playSound(null, p.getX(), p.getY(), p.getZ(), GrappleSounds.MODE_SWITCH, SoundCategory.PLAYERS, 0.8f, 0.9f + m.ordinal() * 0.08f);
        p.sendMessage(Text.translatable("message.grapple.mode", m.displayName()), true);
        GrappleNet.broadcastAnimation(p, GrappleNet.ANIM_MODE);
    }

    public static void fire(ServerPlayerEntity p) {
        ItemStack s = p.getMainHandStack();
        if (!GrappleCuffsItem.isCuffs(s)) return;
        if (p.getItemCooldownManager().isCoolingDown(GrappleItems.GRAPPLE_CUFFS)) return;
        CombatWebMode m = GrappleCuffsItem.getMode(s);
        ServerWorld w = p.getServerWorld();
        w.spawnEntity(CombatWebProjectileEntity.create(p, m));
        p.getItemCooldownManager().set(GrappleItems.GRAPPLE_CUFFS, m.cooldown);
        float pitch = switch (m) {
            case WEB_SHOT -> 1.25f;
            case WEB_YANK -> 1.1f;
            case TASER_WEB -> 0.95f;
            case WEB_GRENADE -> 0.75f;
        };
        w.playSound(null, p.getX(), p.getEyeY(), p.getZ(), GrappleSounds.FIRE, SoundCategory.PLAYERS, 1f, pitch);
        if (m == CombatWebMode.TASER_WEB) w.playSound(null, p.getX(), p.getEyeY(), p.getZ(), GrappleSounds.TASER, SoundCategory.PLAYERS, 0.35f, 1.6f);
        GrappleNet.broadcastAnimation(p, m == CombatWebMode.WEB_GRENADE ? GrappleNet.ANIM_LOB : GrappleNet.ANIM_STRAND_R);
    }
}
