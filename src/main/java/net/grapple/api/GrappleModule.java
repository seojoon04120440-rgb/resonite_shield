package net.grapple.api;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

/**
 * 확장 모듈. 나중에 나노테크 슈트(강철 거미 다리, 나노 아머 등)를 이 인터페이스로 붙인다.
 * {@link GrappleModules#register} 로 등록하면, {@link #isActive} 가 참인 동안 성능 보정과 이벤트를 받는다.
 * 모든 이벤트 메서드는 서버에서만 불린다. {@link #modify} 는 서버·클라이언트 양쪽에서 불리므로
 * 양쪽에 똑같이 보이는 정보(장착 갑옷, 손에 든 아이템, NBT)만 보고 판단해야 한다.
 */
public interface GrappleModule {
    boolean isActive(PlayerEntity player);

    default void modify(PlayerEntity player, GrappleStats stats) {}

    /** 줄이 블록에 걸렸을 때. kind = GrappleLineEntity.KIND_* */
    default void onAttach(ServerPlayerEntity player, Vec3d anchor, int kind) {}

    default void onRelease(ServerPlayerEntity player, int kind) {}

    default void onBind(ServerPlayerEntity player, LivingEntity target) {}

    default void onFinisher(ServerPlayerEntity player, LivingEntity target) {}

    default void onCombo(ServerPlayerEntity player, int combo, boolean perfect) {}

    /** 스윙 중 매 틱 */
    default void onSwingTick(ServerPlayerEntity player, Vec3d anchor) {}
}
