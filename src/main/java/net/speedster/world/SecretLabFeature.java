package net.speedster.world;

import com.mojang.serialization.Codec;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.EndRodBlock;
import net.minecraft.block.WallRedstoneTorchBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.LootableContainerBlockEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;
import net.speedster.SpeedsterMod;

/**
 * 비밀 연구실 (코드로 생성, 11x9, 높이 6).
 *  - 회색 콘크리트 벽 + 착색 유리(강화 유리) 창 + 철창, 노랑·검정 경고 줄무늬 출입구
 *  - 실험대: 제작대·대장장이 작업대·양조대·가마솥·지도 제작대
 *  - 붉은 경고등(레드스톤 벽 횃불), 천장 조명
 *  - 한가운데 유리 캡슐: 은빛 에너지 코어(바다 랜턴 바닥 + 위에서 내려오는 엔드 막대) 속 상자 = 혈청 (loot_tables/chests/secret_lab)
 * 물 위·가파른 곳에는 만들지 않는다.
 */
public class SecretLabFeature extends Feature<DefaultFeatureConfig> {
    public static final int HX = 5, HZ = 4, H = 6;

    public SecretLabFeature(Codec<DefaultFeatureConfig> codec) {
        super(codec);
    }

    @Override
    public boolean generate(FeatureContext<DefaultFeatureConfig> ctx) {
        StructureWorldAccess w = ctx.getWorld();
        Random r = ctx.getRandom();
        BlockPos o = ctx.getOrigin();
        int cx = o.getX(), cz = o.getZ();
        int y0 = w.getTopY(Heightmap.Type.WORLD_SURFACE_WG, cx, cz) - 1;
        if (y0 <= w.getBottomY() + 10) return false;
        int min = y0, max = y0;
        for (int dx : new int[]{-HX, 0, HX}) for (int dz : new int[]{-HZ, 0, HZ}) {
            int y = w.getTopY(Heightmap.Type.OCEAN_FLOOR_WG, cx + dx, cz + dz) - 1;
            if (!w.getFluidState(new BlockPos(cx + dx, w.getTopY(Heightmap.Type.WORLD_SURFACE_WG, cx + dx, cz + dz) - 1, cz + dz)).isEmpty()) return false;
            min = Math.min(min, y);
            max = Math.max(max, y);
        }
        if (max - min > 3) return false;
        y0 = max;

        BlockState concrete = Blocks.GRAY_CONCRETE.getDefaultState(), light = Blocks.LIGHT_GRAY_CONCRETE.getDefaultState();
        BlockPos.Mutable m = new BlockPos.Mutable();
        // 기초 + 바닥 (체커)
        for (int dx = -HX; dx <= HX; dx++) for (int dz = -HZ; dz <= HZ; dz++) {
            int x = cx + dx, z = cz + dz;
            for (int y = y0 - 1; y >= y0 - 8; y--) {
                m.set(x, y, z);
                if (!w.getBlockState(m).isAir() && w.getFluidState(m).isEmpty() && w.getBlockState(m).isSolidBlock(w, m)) break;
                set(w, m, Blocks.STONE_BRICKS.getDefaultState());
            }
            set(w, m.set(x, y0, z), ((dx + dz) & 1) == 0 ? Blocks.POLISHED_ANDESITE.getDefaultState() : Blocks.SMOOTH_STONE.getDefaultState());
            for (int y = y0 + 1; y <= y0 + H + 2; y++) set(w, m.set(x, y, z), Blocks.AIR.getDefaultState());
        }
        // 벽
        for (int dx = -HX; dx <= HX; dx++) for (int dz = -HZ; dz <= HZ; dz++) {
            boolean edge = Math.abs(dx) == HX || Math.abs(dz) == HZ;
            if (!edge) continue;
            boolean corner = Math.abs(dx) == HX && Math.abs(dz) == HZ;
            for (int y = 1; y <= H - 1; y++) {
                BlockState s = corner ? Blocks.POLISHED_DEEPSLATE.getDefaultState() : (y == H - 1 ? light : concrete);
                boolean window = !corner && (y == 2 || y == 3) && ((Math.abs(dz) == HZ && Math.abs(dx) % 2 == 0 && Math.abs(dx) >= 2)
                        || (Math.abs(dx) == HX && Math.abs(dz) % 2 == 1));
                if (window) s = Blocks.TINTED_GLASS.getDefaultState();
                set(w, m.set(cx + dx, y0 + y, cz + dz), s);
            }
        }
        // 출입구 (앞면 = -Z) + 경고 줄무늬
        for (int y = 1; y <= 2; y++) set(w, m.set(cx, y0 + y, cz - HZ), Blocks.AIR.getDefaultState());
        for (int dx = -1; dx <= 1; dx += 2) for (int y = 1; y <= 3; y++)
            set(w, m.set(cx + dx, y0 + y, cz - HZ), ((y & 1) == 0 ? Blocks.YELLOW_CONCRETE : Blocks.BLACK_CONCRETE).getDefaultState());
        set(w, m.set(cx, y0 + 3, cz - HZ), Blocks.YELLOW_CONCRETE.getDefaultState());
        set(w, m.set(cx, y0 + 4, cz - HZ - 1), Blocks.REDSTONE_WALL_TORCH.getDefaultState().with(WallRedstoneTorchBlock.FACING, Direction.NORTH));
        // 지붕 + 조명
        for (int dx = -HX; dx <= HX; dx++) for (int dz = -HZ; dz <= HZ; dz++) {
            boolean lamp = Math.abs(dx) == 3 && Math.abs(dz) == 2;
            set(w, m.set(cx + dx, y0 + H, cz + dz), lamp ? Blocks.SEA_LANTERN.getDefaultState() : (Math.abs(dx) == HX || Math.abs(dz) == HZ ? light : concrete));
        }
        // 철창 칸막이
        for (int dz = -2; dz <= 2; dz++) {
            if (dz == 0) continue;
            set(w, m.set(cx - 2, y0 + 1, cz + dz), Blocks.IRON_BARS.getDefaultState());
            set(w, m.set(cx + 2, y0 + 1, cz + dz), Blocks.IRON_BARS.getDefaultState());
        }
        // 실험대
        BlockState[] left = {Blocks.CRAFTING_TABLE.getDefaultState(), Blocks.SMITHING_TABLE.getDefaultState(), Blocks.CAULDRON.getDefaultState(),
                Blocks.CARTOGRAPHY_TABLE.getDefaultState(), Blocks.CRAFTING_TABLE.getDefaultState()};
        for (int i = 0; i < 5; i++) set(w, m.set(cx - HX + 1, y0 + 1, cz - 2 + i), left[i]);
        for (int i = 0; i < 5; i++) {
            set(w, m.set(cx + HX - 1, y0 + 1, cz - 2 + i), i % 2 == 0 ? Blocks.POLISHED_ANDESITE.getDefaultState() : Blocks.IRON_BLOCK.getDefaultState());
            if (i % 2 == 0) set(w, m.set(cx + HX - 1, y0 + 2, cz - 2 + i), Blocks.BREWING_STAND.getDefaultState());
        }
        // 경고등 (안쪽 벽)
        set(w, m.set(cx - HX + 1, y0 + 4, cz + HZ - 1), Blocks.REDSTONE_WALL_TORCH.getDefaultState().with(WallRedstoneTorchBlock.FACING, Direction.EAST));
        set(w, m.set(cx + HX - 1, y0 + 4, cz + HZ - 1), Blocks.REDSTONE_WALL_TORCH.getDefaultState().with(WallRedstoneTorchBlock.FACING, Direction.WEST));
        set(w, m.set(cx - HX + 1, y0 + 4, cz - HZ + 1), Blocks.REDSTONE_WALL_TORCH.getDefaultState().with(WallRedstoneTorchBlock.FACING, Direction.EAST));
        set(w, m.set(cx + HX - 1, y0 + 4, cz - HZ + 1), Blocks.REDSTONE_WALL_TORCH.getDefaultState().with(WallRedstoneTorchBlock.FACING, Direction.WEST));
        // 중앙 캡슐: 바닥 에너지 코어 + 유리 원통 + 위에서 내려오는 엔드 막대
        set(w, m.set(cx, y0, cz), Blocks.SEA_LANTERN.getDefaultState());
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (dx == 0 && dz == 0) continue;
            set(w, m.set(cx + dx, y0, cz + dz), Blocks.IRON_BLOCK.getDefaultState());
            for (int y = 1; y <= 3; y++) set(w, m.set(cx + dx, y0 + y, cz + dz), Blocks.GLASS.getDefaultState());
            set(w, m.set(cx + dx, y0 + 4, cz + dz), Blocks.IRON_BLOCK.getDefaultState());
        }
        set(w, m.set(cx, y0 + 4, cz), Blocks.SEA_LANTERN.getDefaultState());
        set(w, m.set(cx, y0 + 3, cz), Blocks.END_ROD.getDefaultState().with(EndRodBlock.FACING, Direction.DOWN));
        set(w, m.set(cx, y0 + 2, cz), Blocks.AIR.getDefaultState());
        BlockPos chest = new BlockPos(cx, y0 + 1, cz);
        set(w, chest, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, Direction.NORTH));
        BlockEntity be = w.getBlockEntity(chest);
        if (be instanceof LootableContainerBlockEntity l) l.setLootTable(SpeedsterMod.id("chests/secret_lab"), r.nextLong());
        return true;
    }

    private static void set(StructureWorldAccess w, BlockPos p, BlockState s) {
        w.setBlockState(p, s, 3);
    }
}
