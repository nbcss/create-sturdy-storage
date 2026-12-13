package io.github.nbcss.sturdystorage.content.vault;

import com.simibubi.create.api.connectivity.ConnectivityHandler;
import com.simibubi.create.foundation.blockEntity.IMultiBlockEntityContainer;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.createmod.catnip.nbt.NBTHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Objects;

public class SturdyVaultBlockEntity extends SmartBlockEntity implements IMultiBlockEntityContainer {

    public static final int MAX_WIDTH = 3;

    private static final String TAG_UNINITIALIZED = "Uninitialized";
    private static final String TAG_LAST_KNOWN_POS = "LastKnownPos";
    private static final String TAG_CONTROLLER = "Controller";
    private static final String TAG_WIDTH = "Size";
    private static final String TAG_LENGTH = "Length";

    protected BlockPos controller;
    protected BlockPos lastKnownPos;
    protected boolean updateConnectivity;
    protected int width = 1;
    protected int length = 1;

    public SturdyVaultBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
    }

    protected void updateConnectivity() {
        updateConnectivity = false;
        if (level == null || level.isClientSide()) {
            return;
        }
        if (isController()) {
            ConnectivityHandler.formMulti(this);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (lastKnownPos == null) {
            lastKnownPos = getBlockPos();
        } else if (!lastKnownPos.equals(worldPosition)) {
            removeController(true);
            lastKnownPos = worldPosition;
            return;
        }
        if (updateConnectivity) {
            updateConnectivity();
        }
    }

    // ---- IMultiBlockEntityContainer ----

    @Override
    public BlockPos getLastKnownPos() {
        return lastKnownPos;
    }

    @Override
    public boolean isController() {
        return controller == null || worldPosition.equals(controller);
    }

    @Override
    @SuppressWarnings("unchecked")
    public SturdyVaultBlockEntity getControllerBE() {
        if (isController()) {
            return this;
        }
        if (level == null) {
            return null;
        }
        BlockEntity be = level.getBlockEntity(controller);
        return be instanceof SturdyVaultBlockEntity vault ? vault : null;
    }

    @Override
    public BlockPos getController() {
        return isController() ? worldPosition : controller;
    }

    @Override
    public void setController(BlockPos controller) {
        if (level == null || (level.isClientSide && !isVirtual())) {
            return;
        }
        if (controller.equals(this.controller)) {
            return;
        }
        this.controller = controller;
        invalidateCapabilities();
        setChanged();
        sendData();
    }

    @Override
    public void removeController(boolean keepContents) {
        if (level == null || level.isClientSide()) {
            return;
        }
        updateConnectivity = true;
        controller = null;
        width = 1;
        length = 1;

        BlockState state = getBlockState();
        if (SturdyVaultBlock.isVault(state)) {
            level.setBlock(worldPosition, state.setValue(SturdyVaultBlock.LARGE, false), 22);
        }
        invalidateCapabilities();
        setChanged();
        sendData();
    }

    @Override
    public void preventConnectivityUpdate() {
        updateConnectivity = false;
    }

    @Override
    public void notifyMultiUpdated() {
        BlockState state = getBlockState();
        if (level != null && SturdyVaultBlock.isVault(state)) {
            level.setBlock(worldPosition, state.setValue(SturdyVaultBlock.LARGE, width > 2), 6);
        }
        invalidateCapabilities();
        setChanged();
    }

    @Override
    public Axis getMainConnectionAxis() {
        return getMainAxisOf(this);
    }

    @Override
    public int getMaxLength(Axis longAxis, int width) {
        return longAxis == Axis.Y ? getMaxWidth() : getMaxLength(width);
    }

    public static int getMaxLength(int width) {
        return width * 3;
    }

    @Override
    public int getMaxWidth() {
        return MAX_WIDTH;
    }

    @Override
    public int getHeight() {
        return length;
    }

    @Override
    public void setHeight(int height) {
        this.length = height;
    }

    @Override
    public int getWidth() {
        return width;
    }

    @Override
    public void setWidth(int width) {
        this.width = width;
    }

    // ---- NBT ----

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        BlockPos controllerBefore = controller;
        int prevWidth = width;
        int prevLength = length;

        updateConnectivity = tag.contains(TAG_UNINITIALIZED);
        lastKnownPos = tag.contains(TAG_LAST_KNOWN_POS) ? NBTHelper.readBlockPos(tag, TAG_LAST_KNOWN_POS) : null;
        controller = tag.contains(TAG_CONTROLLER) ? NBTHelper.readBlockPos(tag, TAG_CONTROLLER) : null;
        if (isController()) {
            width = tag.getInt(TAG_WIDTH);
            length = tag.getInt(TAG_LENGTH);
        }

        if (clientPacket) {
            if (level != null && (!Objects.equals(controllerBefore, controller) ||
                    prevWidth != width || prevLength != length)) {
                level.setBlocksDirty(getBlockPos(), Blocks.AIR.defaultBlockState(), getBlockState());
            }
        }
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        if (updateConnectivity) {
            tag.putBoolean(TAG_UNINITIALIZED, true);
        }
        if (lastKnownPos != null) {
            tag.put(TAG_LAST_KNOWN_POS, NbtUtils.writeBlockPos(lastKnownPos));
        }
        if (isController()) {
            tag.putInt(TAG_WIDTH, width);
            tag.putInt(TAG_LENGTH, length);
        } else {
            tag.put(TAG_CONTROLLER, NbtUtils.writeBlockPos(controller));
        }
        super.write(tag, registries, clientPacket);
    }
}
