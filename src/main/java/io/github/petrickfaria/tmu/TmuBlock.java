package io.github.petrickfaria.tmu;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.Material;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.network.NetworkHooks;
import com.mojang.math.Vector3f;

public final class TmuBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape BASE = box(0, 0, 0, 16, 12, 16);
    private static final DustParticleOptions GOLD = new DustParticleOptions(new Vector3f(1, .72f, .19f), .65f);
    private static final DustParticleOptions VIOLET = new DustParticleOptions(new Vector3f(.73f, .19f, 1), .65f);

    public TmuBlock() {
        super(Properties.of(Material.STONE).strength(5, 24).noOcclusion());
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override public BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TmuEntity(pos, state);
    }

    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return BASE;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof TmuEntity machine) {
            if (player instanceof ServerPlayer serverPlayer) NetworkHooks.openScreen(serverPlayer, machine, pos);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof TmuEntity machine) machine.placedFromItem();
    }

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative()
                && level.getBlockEntity(pos) instanceof TmuEntity machine && machine.hasContents()) {
            ItemStack item = new ItemStack(asItem());
            BlockItem.setBlockEntityData(item, Tmu.ENTITY.get(), machine.saveWithoutMetadata());
            ItemEntity drop = new ItemEntity(level, pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, item);
            drop.setDefaultPickUpDelay();
            level.addFreshEntity(drop);
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        double angle = random.nextDouble() * Math.PI * 2;
        if (random.nextInt(3) == 0) {
            level.addParticle(GOLD, pos.getX() + .5 + Math.cos(angle) * .29,
                    pos.getY() + 1.04 + random.nextDouble() * .55,
                    pos.getZ() + .5 + Math.sin(angle) * .29, 0, .012, 0);
        }
        if (random.nextInt(4) == 0) {
            level.addParticle(VIOLET, pos.getX() + .5 + Math.cos(angle) * .41, pos.getY() + .78,
                    pos.getZ() + .5 + Math.sin(angle) * .41, 0, .008, 0);
        }
    }
}
