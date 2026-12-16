package net.tremor.world;

import com.mojang.serialization.Codec;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;
import net.tremor.registry.TremorBlocks;

/**
 * 운석 충돌 크레이터 (코드로 생성).
 *  - 반지름 7~10 의 그릇 모양 구덩이, 바닥은 그을린 흑요석·현무암·흑암·마그마, 가장자리는 흙·응회암이 솟은 둔덕
 *  - 구덩이 안에 박힌 구리 잔해 (원석 구리 블록, 녹슨 구리)
 *  - 한가운데에 비스듬히 박힌 건틀릿 잔해 (embedded_gauntlet)
 * 물 위·너무 가파른 곳에는 만들지 않는다. 블록은 3x3 청크 안에서만 건드린다(반지름 ≤ 12).
 */
public class MeteorCraterFeature extends Feature<DefaultFeatureConfig> {
    public MeteorCraterFeature(Codec<DefaultFeatureConfig> codec) {
        super(codec);
    }

    @Override
    public boolean generate(FeatureContext<DefaultFeatureConfig> ctx) {
        StructureWorldAccess w = ctx.getWorld();
        Random r = ctx.getRandom();
        BlockPos origin = ctx.getOrigin();
        int cx = origin.getX(), cz = origin.getZ();
        int y0 = w.getTopY(Heightmap.Type.OCEAN_FLOOR_WG, cx, cz);
        if (!w.getFluidState(new BlockPos(cx, y0, cz)).isEmpty()) return false;
        if (y0 <= w.getBottomY() + 12) return false;
        int R = 7 + r.nextInt(4);
        // 너무 가파르면 포기
        int min = y0, max = y0;
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            int h = w.getTopY(Heightmap.Type.OCEAN_FLOOR_WG, cx + (int) (Math.cos(a) * R), cz + (int) (Math.sin(a) * R));
            min = Math.min(min, h);
            max = Math.max(max, h);
        }
        if (max - min > 6) return false;

        double depthMax = R * 0.45;
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int dx = -R - 2; dx <= R + 2; dx++) {
            for (int dz = -R - 2; dz <= R + 2; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz) + r.nextDouble() * 0.6;
                if (d > R + 2) continue;
                int x = cx + dx, z = cz + dz;
                int top = w.getTopY(Heightmap.Type.WORLD_SURFACE_WG, x, z);
                if (d <= R) {
                    int floor = y0 - (int) Math.round((1 - (d / R) * (d / R)) * depthMax);
                    // 구덩이 위를 비운다 (나무·풀 포함)
                    for (int y = floor + 1; y <= Math.max(top, y0) + 3; y++) set(w, m.set(x, y, z), Blocks.AIR.getDefaultState());
                    BlockState surf = floorBlock(r, d / R);
                    set(w, m.set(x, floor, z), surf);
                    set(w, m.set(x, floor - 1, z), r.nextInt(3) == 0 ? Blocks.BASALT.getDefaultState() : Blocks.BLACKSTONE.getDefaultState());
                    set(w, m.set(x, floor - 2, z), Blocks.BLACKSTONE.getDefaultState());
                    // 박힌 구리 잔해
                    if (d > 2.5 && r.nextInt(22) == 0) {
                        BlockState debris = switch (r.nextInt(4)) {
                            case 0 -> Blocks.RAW_COPPER_BLOCK.getDefaultState();
                            case 1 -> Blocks.WEATHERED_COPPER.getDefaultState();
                            case 2 -> Blocks.EXPOSED_CUT_COPPER.getDefaultState();
                            default -> Blocks.OXIDIZED_COPPER.getDefaultState();
                        };
                        set(w, m.set(x, floor + 1, z), debris);
                        if (r.nextBoolean()) set(w, m.set(x, floor + 2, z), Blocks.LIGHTNING_ROD.getDefaultState());
                    }
                } else {
                    // 둔덕: 가장자리가 1~2칸 솟는다
                    int rim = (int) Math.round((1 - (d - R) / 2.0) * 2.0);
                    int base = Math.max(top - 1, y0 - 1);
                    for (int k = 1; k <= rim; k++) {
                        set(w, m.set(x, base + k, z), r.nextInt(3) == 0 ? Blocks.TUFF.getDefaultState() : Blocks.COARSE_DIRT.getDefaultState());
                    }
                    for (int y = base + rim + 1; y <= base + rim + 4; y++) set(w, m.set(x, y, z), Blocks.AIR.getDefaultState());
                }
            }
        }
        int centerFloor = y0 - (int) Math.round(depthMax);
        set(w, m.set(cx, centerFloor, cz), Blocks.CRYING_OBSIDIAN.getDefaultState());
        set(w, m.set(cx, centerFloor + 1, cz), TremorBlocks.EMBEDDED_GAUNTLET.getDefaultState());
        return true;
    }

    private static BlockState floorBlock(Random r, double t) {
        if (t < 0.25) return r.nextInt(3) == 0 ? Blocks.CRYING_OBSIDIAN.getDefaultState() : Blocks.OBSIDIAN.getDefaultState();
        int k = r.nextInt(10);
        if (k == 0) return Blocks.MAGMA_BLOCK.getDefaultState();
        if (k < 4) return Blocks.BASALT.getDefaultState();
        if (k < 7) return Blocks.BLACKSTONE.getDefaultState();
        return t < 0.6 ? Blocks.SMOOTH_BASALT.getDefaultState() : Blocks.COARSE_DIRT.getDefaultState();
    }

    private static void set(StructureWorldAccess w, BlockPos pos, BlockState s) {
        if (w.getBlockState(pos).isOf(Blocks.BEDROCK)) return;
        w.setBlockState(pos, s, 2);
    }
}
