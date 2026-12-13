package io.github.nbcss.sturdystorage.content.vault;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.neoforged.neoforge.common.util.DeferredSoundType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;


import java.util.function.Supplier;

public class TypedItemVaultBlock extends Block implements IWrenchable, IBE<TypedItemVaultBlockEntity> {

    /** The structure's long axis; Y for a vertical (tower) vault. */
    public static final EnumProperty<Axis> AXIS = BlockStateProperties.AXIS;
    public static final BooleanProperty LARGE = BooleanProperty.create("large");

    static final String SILENCE_SOUND_TAG = "SilenceTypedItemVaultSound";
    private static final SoundType SILENCED_METAL = new DeferredSoundType(0.1F, 1.5F,
            () -> SoundEvents.NETHERITE_BLOCK_BREAK,
            () -> SoundEvents.NETHERITE_BLOCK_STEP,
            () -> SoundEvents.NETHERITE_BLOCK_PLACE,
            () -> SoundEvents.NETHERITE_BLOCK_HIT,
            () -> SoundEvents.NETHERITE_BLOCK_FALL);

    private final Supplier<BlockEntityType<TypedItemVaultBlockEntity>> blockEntityType;

    /** Each tier needs its own block entity type: Create only merges parts of the same type into one structure. */
    public TypedItemVaultBlock(Properties properties, Supplier<BlockEntityType<TypedItemVaultBlockEntity>> blockEntityType) {
        super(properties);
        this.blockEntityType = blockEntityType;
        registerDefaultState(defaultBlockState().setValue(AXIS, Axis.Z).setValue(LARGE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS, LARGE);
        super.createBlockStateDefinition(builder);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (context.getPlayer() == null || !context.getPlayer().isShiftKeyDown()) {
            BlockState placedOn = context.getLevel()
                    .getBlockState(context.getClickedPos().relative(context.getClickedFace().getOpposite()));
            Axis preferredAxis = getVaultBlockAxis(placedOn);
            if (preferredAxis != null) {
                return defaultBlockState().setValue(AXIS, preferredAxis);
            }
        }
        // Otherwise the vault extends away from the player, vertically when looking steeply up or down.
        return defaultBlockState().setValue(AXIS, context.getNearestLookingDirection().getAxis());
    }

    @Override
    protected void onPlace(BlockState state,
                           @NotNull Level level,
                           @NotNull BlockPos pos,
                           BlockState oldState, boolean movedByPiston) {
        if (oldState.getBlock() == state.getBlock() || movedByPiston) {
            return;
        }
        withBlockEntityDo(level, pos, TypedItemVaultBlockEntity::updateConnectivity);
    }

    @Override
    protected void onRemove(BlockState state,
                            @NotNull Level level,
                            @NotNull BlockPos pos,
                            @NotNull BlockState newState, boolean movedByPiston) {
        if (!state.hasBlockEntity() || (state.getBlock() == newState.getBlock() && newState.hasBlockEntity())) {
            return;
        }
        TypedItemVaultBlockEntity vault = getBlockEntity(level, pos);
        IBE.onRemove(state, level, pos, newState);
        if (vault != null && !level.isClientSide()) {
            // The rest of the structure keeps what it can hold; only the overflow drops here.
            TypedItemVaultBlockEntity.dissolveStructure(level, vault, pos, () -> {
            });
        }
    }

    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        BlockState rotated = getRotatedBlockState(state, context.getClickedFace()).setValue(LARGE, false);
        if (rotated.getValue(AXIS) == state.getValue(AXIS)) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        // The turned block leaves its structure; the contents go back into whatever re-forms around it.
        if (level.getBlockEntity(pos) instanceof TypedItemVaultBlockEntity vault) {
            TypedItemVaultBlockEntity.dissolveStructure(level, vault, pos, () -> {
                vault.removeController(true);
                level.setBlock(pos, updateAfterWrenched(rotated, context), Block.UPDATE_ALL);
            });
        } else {
            level.setBlock(pos, updateAfterWrenched(rotated, context), Block.UPDATE_ALL);
        }
        IWrenchable.playRotateSound(level, pos);
        return InteractionResult.SUCCESS;
    }

    public static boolean isVault(BlockState state) {
        return state.getBlock() instanceof TypedItemVaultBlock;
    }

    @Nullable
    public static Axis getVaultBlockAxis(BlockState state) {
        return isVault(state) ? state.getValue(AXIS) : null;
    }

    public static boolean isLarge(BlockState state) {
        return isVault(state) && state.getValue(LARGE);
    }

    @Override
    protected @NotNull BlockState rotate(BlockState state, Rotation rotation) {
        Axis axis = state.getValue(AXIS);
        if (axis == Axis.Y) {
            return state;
        }
        return state.setValue(AXIS,
                rotation.rotate(Direction.fromAxisAndDirection(axis, AxisDirection.POSITIVE)).getAxis());
    }

    @Override
    protected @NotNull BlockState mirror(@NotNull BlockState state, @NotNull Mirror mirror) {
        return state;
    }

    @Override
    protected boolean hasAnalogOutputSignal(@NotNull BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos) {
        return level.getBlockEntity(pos) instanceof TypedItemVaultBlockEntity vault ? vault.getComparatorSignal() : 0;
    }

    @Override
    public @NotNull SoundType getSoundType(@NotNull BlockState state,
                                           @NotNull LevelReader level,
                                           @NotNull BlockPos pos,
                                           @Nullable Entity entity) {
        SoundType soundType = super.getSoundType(state, level, pos, entity);
        if (entity != null && entity.getPersistentData().contains(SILENCE_SOUND_TAG)) {
            return SILENCED_METAL;
        }
        return soundType;
    }

    @Override
    public Class<TypedItemVaultBlockEntity> getBlockEntityClass() {
        return TypedItemVaultBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends TypedItemVaultBlockEntity> getBlockEntityType() {
        return blockEntityType.get();
    }
}
