package net.grapple.combat;

import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * 전투 웹 발사 모드 4종. 커프 NBT "CombatMode" 에 순서 번호로 저장된다.
 * 쿨다운은 틱, 속도는 블록/틱, gravity 는 틱당 낙하 가속.
 */
public enum CombatWebMode {
    WEB_SHOT("web_shot", 0xF2F6FF, Formatting.WHITE, 8, 3.6f, 0.0f, 14),
    WEB_YANK("web_yank", 0x9FE8FF, Formatting.AQUA, 14, 3.2f, 0.0f, 14),
    TASER_WEB("taser_web", 0x4FA8FF, Formatting.BLUE, 34, 3.4f, 0.0f, 14),
    WEB_GRENADE("web_grenade", 0xFFE08A, Formatting.GOLD, 56, 1.45f, 0.055f, 80);

    public final String id;
    public final int rgb;
    public final Formatting formatting;
    public final int cooldown;
    public final float speed;
    public final float gravity;
    public final int life;

    CombatWebMode(String id, int rgb, Formatting formatting, int cooldown, float speed, float gravity, int life) {
        this.id = id;
        this.rgb = rgb;
        this.formatting = formatting;
        this.cooldown = cooldown;
        this.speed = speed;
        this.gravity = gravity;
        this.life = life;
    }

    public static CombatWebMode byIndex(int i) {
        CombatWebMode[] v = values();
        return v[Math.floorMod(i, v.length)];
    }

    public CombatWebMode next() {
        return byIndex(ordinal() + 1);
    }

    public Text displayName() {
        return Text.translatable("combat_web." + id).formatted(formatting);
    }

    public float[] color() {
        return new float[]{((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f};
    }
}
