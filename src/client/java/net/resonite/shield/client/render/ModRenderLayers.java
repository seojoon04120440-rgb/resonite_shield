package net.resonite.shield.client.render;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

/**
 * 가산 합성(Additive Blending) 에너지 리본용 렌더 레이어.
 * RenderPhase 의 protected 상수를 쓰기 위해 RenderLayer 를 상속만 한다 (인스턴스는 만들지 않음).
 *  - LIGHTNING_TRANSPARENCY : glBlendFunc(SRC_ALPHA, ONE) → 겹칠수록 밝아지는 가산 합성
 *  - LIGHTNING_PROGRAM      : 위치 + 정점 색만 쓰는 셰이더 (텍스처 없이 정점 알파로 가장자리를 부드럽게)
 *  - COLOR_MASK             : 깊이를 쓰지 않아 리본끼리 가리지 않음
 */
public final class ModRenderLayers extends RenderLayer {
    private ModRenderLayers(String name, VertexFormat format, VertexFormat.DrawMode mode, int size,
                            boolean crumbling, boolean translucent, Runnable start, Runnable end) {
        super(name, format, mode, size, crumbling, translucent, start, end);
    }

    public static final RenderLayer ENERGY_RIBBON = RenderLayer.of(
            "resonite_shield_energy_ribbon",
            VertexFormats.POSITION_COLOR,
            VertexFormat.DrawMode.QUADS,
            4096,
            false,
            true,
            RenderLayer.MultiPhaseParameters.builder()
                    .program(LIGHTNING_PROGRAM)
                    .transparency(LIGHTNING_TRANSPARENCY)
                    .cull(DISABLE_CULLING)
                    .writeMaskState(COLOR_MASK)
                    .depthTest(LEQUAL_DEPTH_TEST)
                    .build(false));

    /** 같은 가산 합성이지만 깊이 검사 없이 항상 보인다 (조준 보조의 적 표시·조준점). */
    public static final RenderLayer ENERGY_RIBBON_XRAY = RenderLayer.of(
            "resonite_shield_energy_ribbon_xray",
            VertexFormats.POSITION_COLOR,
            VertexFormat.DrawMode.QUADS,
            2048,
            false,
            true,
            RenderLayer.MultiPhaseParameters.builder()
                    .program(LIGHTNING_PROGRAM)
                    .transparency(LIGHTNING_TRANSPARENCY)
                    .cull(DISABLE_CULLING)
                    .writeMaskState(COLOR_MASK)
                    .depthTest(ALWAYS_DEPTH_TEST)
                    .build(false));
}
