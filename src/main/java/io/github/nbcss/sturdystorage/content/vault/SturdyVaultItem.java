package io.github.nbcss.sturdystorage.content.vault;

import com.simibubi.create.api.connectivity.ConnectivityHandler;
import com.simibubi.create.content.equipment.symmetryWand.SymmetryWandItem;
import io.github.nbcss.sturdystorage.registry.ModBlockEntityTypes;
import net.createmod.catnip.math.VecHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;


public class SturdyVaultItem extends BlockItem {

    public SturdyVaultItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public @NotNull InteractionResult place(@NotNull BlockPlaceContext context) {
        InteractionResult result = super.place(context);
        if (result.consumesAction()) {
            tryMultiPlace(context);
        }
        return result;
    }

    @Override
    protected boolean updateCustomBlockEntityTag(@NotNull BlockPos pos,
                                                 Level level,
                                                 @Nullable Player player,
                                                 @NotNull ItemStack stack,
                                                 @NotNull BlockState state) {
        if (level.getServer() == null) {
            return false;
        }

        CustomData blockEntityData = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        if (blockEntityData != null) {
            CompoundTag tag = blockEntityData.copyTag();
            tag.remove("Length");
            tag.remove("Size");
            tag.remove("Controller");
            tag.remove("LastKnownPos");
            tag.remove(SturdyVaultBlockEntity.TAG_ITEMS); // a picked-block copy must not duplicate the contents
            BlockEntity.addEntityType(tag, ModBlockEntityTypes.STURDY_VAULT.get());
            stack.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(tag));
        }
        return super.updateCustomBlockEntityTag(pos, level, player, stack, state);
    }

    private void tryMultiPlace(BlockPlaceContext context) {
        Player player = context.getPlayer();
        if (player == null || player.isShiftKeyDown()) {
            return;
        }
        Level level = context.getLevel();
        Direction face = context.getClickedFace();
        BlockPos pos = context.getClickedPos();
        BlockPos placedOnPos = pos.relative(face.getOpposite());
        BlockState placedOnState = level.getBlockState(placedOnPos);
        Axis vaultAxis = SturdyVaultBlock.getVaultBlockAxis(placedOnState);
        if (vaultAxis == null || face.getAxis() != vaultAxis || SymmetryWandItem.presentInHotbar(player)) {
            return;
        }

        SturdyVaultBlockEntity part = ConnectivityHandler.partAt(ModBlockEntityTypes.STURDY_VAULT.get(), level, placedOnPos);
        SturdyVaultBlockEntity controller = part == null ? null : part.getControllerBE();
        if (controller == null) {
            return;
        }
        int width = controller.getWidth();
        if (width == 1) {
            return;
        }

        Direction vaultFacing = Direction.fromAxisAndDirection(vaultAxis, AxisDirection.POSITIVE);
        BlockPos startPos = face == vaultFacing.getOpposite()
                ? controller.getBlockPos().relative(vaultFacing.getOpposite())
                : controller.getBlockPos().relative(vaultFacing, controller.getHeight());
        if (VecHelper.getCoordinate(startPos, vaultAxis) != VecHelper.getCoordinate(pos, vaultAxis)) {
            return;
        }

        int toPlace = 0;
        for (int a = 0; a < width; a++) {
            for (int b = 0; b < width; b++) {
                BlockState blockState = level.getBlockState(layerPos(startPos, vaultAxis, a, b));
                if (SturdyVaultBlock.isVault(blockState)) {
                    continue;
                }
                if (!blockState.canBeReplaced()) {
                    return;
                }
                toPlace++;
            }
        }
        if (!player.isCreative() && context.getItemInHand().getCount() < toPlace) {
            return;
        }

        for (int a = 0; a < width; a++) {
            for (int b = 0; b < width; b++) {
                BlockPos offsetPos = layerPos(startPos, vaultAxis, a, b);
                if (SturdyVaultBlock.isVault(level.getBlockState(offsetPos))) {
                    continue;
                }
                player.getPersistentData().putBoolean(SturdyVaultBlock.SILENCE_SOUND_TAG, true);
                super.place(BlockPlaceContext.at(context, offsetPos, face));
                player.getPersistentData().remove(SturdyVaultBlock.SILENCE_SOUND_TAG);
            }
        }
    }

    private static BlockPos layerPos(BlockPos start, Axis vaultAxis, int a, int b) {
        return switch (vaultAxis) {
            case X -> start.offset(0, a, b);
            case Y -> start.offset(a, 0, b);
            case Z -> start.offset(a, b, 0);
        };
    }
}
