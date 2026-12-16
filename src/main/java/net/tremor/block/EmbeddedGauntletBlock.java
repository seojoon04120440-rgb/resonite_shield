package net.tremor.block;

import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.tremor.registry.TremorBlocks;
import net.tremor.registry.TremorSounds;
import org.jetbrains.annotations.Nullable;

/**
 * 크레이터 중앙에 비스듬히 박힌 건틀릿 잔해. 그을린 암석 받침(블록 모델) + 건틀릿(블록엔티티 렌더러).
 * 우클릭하면 뽑기 시작 (EmbeddedGauntletBlockEntity). 부술 수 없다.
 */
public class EmbeddedGauntletBlock extends BlockWithEntity {
    private static final VoxelShape SHAPE = createCuboidShape(2, 0, 2, 14, 7, 14);

    public EmbeddedGauntletBlock(Settings settings) {
        super(settings);
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext ctx) {
        return SHAPE;
    }

    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new EmbeddedGauntletBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        return world.isClient ? null : checkType(type, TremorBlocks.EMBEDDED_BE, EmbeddedGauntletBlockEntity::serverTick);
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (world.isClient) return ActionResult.SUCCESS;
        if (world.getBlockEntity(pos) instanceof EmbeddedGauntletBlockEntity be) be.startExtract(player);
        return ActionResult.CONSUME;
    }

    /** 맥동하는 잔해: 연기와 진동 스파크, 가끔 낮은 웅웅거림. (멀리서 보이는 기둥은 렌더러가 그림) */
    @Override
    public void randomDisplayTick(BlockState state, World world, BlockPos pos, Random random) {
        double x = pos.getX() + 0.5, y = pos.getY() + 0.6, z = pos.getZ() + 0.5;
        for (int i = 0; i < 2; i++) {
            world.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, x + random.nextGaussian() * 0.3, y, z + random.nextGaussian() * 0.3,
                    0, 0.04 + random.nextDouble() * 0.03, 0);
        }
        for (int i = 0; i < 3; i++) {
            world.addParticle(ParticleTypes.ELECTRIC_SPARK, x + random.nextGaussian() * 0.4, y + random.nextDouble() * 0.8,
                    z + random.nextGaussian() * 0.4, random.nextGaussian() * 0.1, 0.1, random.nextGaussian() * 0.1);
        }
        if (random.nextInt(5) == 0) {
            world.playSound(x, y, z, TremorSounds.METEOR_HUM, SoundCategory.BLOCKS, 0.6f, 0.8f + random.nextFloat() * 0.3f, false);
        }
    }
}
