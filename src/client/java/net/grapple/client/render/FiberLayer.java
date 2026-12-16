package net.grapple.client.render;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

/** 나노 섬유 줄: 가산이 아닌 일반 반투명 (밝은 하늘 앞에서도 줄이 보이도록). 깊이는 쓰지 않는다. */
public final class FiberLayer extends RenderLayer {
    private FiberLayer(String name, VertexFormat format, VertexFormat.DrawMode mode, int size,
                       boolean crumbling, boolean translucent, Runnable start, Runnable end) {
        super(name, format, mode, size, crumbling, translucent, start, end);
    }

    public static final RenderLayer FIBER = RenderLayer.of(
            "grapple_fiber",
            VertexFormats.POSITION_COLOR,
            VertexFormat.DrawMode.QUADS,
            8192,
            false,
            true,
            RenderLayer.MultiPhaseParameters.builder()
                    .program(COLOR_PROGRAM)
                    .transparency(TRANSLUCENT_TRANSPARENCY)
                    .cull(DISABLE_CULLING)
                    .writeMaskState(COLOR_MASK)
                    .depthTest(LEQUAL_DEPTH_TEST)
                    .build(false));
}
