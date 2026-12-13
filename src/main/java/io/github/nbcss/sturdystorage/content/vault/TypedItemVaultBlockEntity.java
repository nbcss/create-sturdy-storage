package io.github.nbcss.sturdystorage.content.vault;

import io.github.nbcss.sturdystorage.api.TypedItemStorage;
import com.simibubi.create.api.connectivity.ConnectivityHandler;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.api.packager.InventoryIdentifier;
import com.simibubi.create.foundation.blockEntity.IMultiBlockEntityContainer;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import io.github.nbcss.sturdystorage.CreateSturdyStorage;
import io.github.nbcss.sturdystorage.content.vault.storage.TypedItemVault;
import io.github.nbcss.sturdystorage.content.vault.storage.TypedItemVaultInventory;
import net.createmod.catnip.lang.LangBuilder;
import net.createmod.catnip.nbt.NBTHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Clearable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.EmptyItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

public class TypedItemVaultBlockEntity extends SmartBlockEntity implements IMultiBlockEntityContainer.Inventory, Clearable,
        IHaveGoggleInformation, TypedItemStorage.Provider {

    public static final int MAX_WIDTH = 3;

    private static final String TAG_UNINITIALIZED = "Uninitialized";
    private static final String TAG_LAST_KNOWN_POS = "LastKnownPos";
    private static final String TAG_CONTROLLER = "Controller";
    private static final String TAG_WIDTH = "Size";
    private static final String TAG_LENGTH = "Length";
    static final String TAG_ITEMS = "Items";
    private static final String TAG_SUMMARY = "Summary";
    /** Minimum ticks between two syncs of the storage summary to clients. */
    private static final int SYNC_RATE = 10;

    protected BlockPos controller;
    protected BlockPos lastKnownPos;
    protected boolean updateConnectivity;
    protected int width = 1;
    protected int length = 1;

    /** Controller only, server side: the structure's contents. Created on first use. */
    @Nullable
    private TypedItemVault storage;
    @Nullable
    private TypedItemVaultInventory inventory;
    /** {@link VaultCapacity#generation()} the limits were last computed for. */
    private int capacityGeneration = -1;
    private boolean comparatorDirty;
    /** the signal neighbours were last told about; -1 forces the next update through. */
    private int lastComparatorSignal = -1;
    /** Server side: the summary clients see for the goggles is out of date. */
    private boolean summaryDirty;
    private int syncCooldown;
    /** Controller only, client side: the summary last synced, for the goggle tooltip. */
    private long clientTypes;
    private long clientTypeCapacity;
    private long clientUnits;
    private long clientUnitCapacity;

    public TypedItemVaultBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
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
        if (storage != null && capacityGeneration != VaultCapacity.generation()) {
            updateCapacity(); // the capacity data map was reloaded
        }
        if (comparatorDirty && level != null && !level.isClientSide()) {
            comparatorDirty = false;
            if (isController()) {
                updateComparators();
            }
        }
        if (level != null && !level.isClientSide() && isController()) {
            if (syncCooldown > 0) {
                syncCooldown--;
            } else if (summaryDirty) {
                summaryDirty = false;
                syncCooldown = SYNC_RATE;
                sendData();
            }
        }
    }

    // ---- storage ----

    /**
     * The structure's item handler, exposed through the capability on every part. Empty on the client; null if the
     * controller isn't loaded.
     */
    @Nullable
    public IItemHandler getItemHandler() {
        if (level != null && level.isClientSide()) {
            return EmptyItemHandler.INSTANCE;
        }
        TypedItemVaultBlockEntity controllerBE = getLoadedServerController();
        if (controllerBE == null) {
            return null;
        }
        controllerBE.getOrCreateStorage();
        return controllerBE.inventory;
    }

    /** The structure's storage, looked up through the controller; null on the client or if it isn't loaded. */
    @Nullable
    @Override
    public TypedItemVault getTypedItemStorage() {
        TypedItemVaultBlockEntity controllerBE = getLoadedServerController();
        return controllerBE == null ? null : controllerBE.getOrCreateStorage();
    }

    @Nullable
    private TypedItemVaultBlockEntity getLoadedServerController() {
        if (level == null || level.isClientSide()) {
            return null;
        }
        return getControllerBE();
    }

    private TypedItemVault getOrCreateStorage() {
        if (storage == null) {
            storage = new TypedItemVault();
            inventory = new TypedItemVaultInventory(storage);
            storage.setChangeListener(this::onStorageChanged);
            updateCapacity();
        }
        return storage;
    }

    private void onStorageChanged() {
        comparatorDirty = true;
        summaryDirty = true;
        if (inventory != null) {
            inventory.incrementVersion();
        }
        if (level != null) {
            // Marks the chunk for saving without the comparator updates setChanged() would send on every change.
            level.blockEntityChanged(worldPosition);
        }
    }

    /** Recomputes the limits from the structure size and this block's {@link VaultCapacity} data map entry. */
    private void updateCapacity() {
        capacityGeneration = VaultCapacity.generation();
        comparatorDirty = true;
        summaryDirty = true;
        if (storage != null) {
            VaultCapacity perBlock = VaultCapacity.of(getBlockState());
            long blocks = getBlockCount();
            storage.setCapacity(blocks * perBlock.units(), blocks * perBlock.types());
            if (inventory != null) {
                inventory.incrementVersion(); // slot limits changed
            }
        }
    }

    // ---- comparator ----

    /** The structure's comparator signal (0–15), read by every part. */
    public int getComparatorSignal() {
        TypedItemVaultBlockEntity controllerBE = getLoadedServerController();
        if (controllerBE == null || controllerBE.storage == null) {
            return 0;
        }
        return controllerBE.storage.comparatorSignal();
    }

    private void updateComparators() {
        if (level == null) {
            return;
        }
        int signal = getComparatorSignal();
        if (signal == lastComparatorSignal) {
            return;
        }
        lastComparatorSignal = signal;

        List<BlockPos> parts = getPartPositions();
        BoundingBox bounds = BoundingBox.fromCorners(parts.getFirst(), parts.getLast());
        Block block = getBlockState().getBlock();
        for (BlockPos pos : parts) {
            boolean onSide = pos.getX() == bounds.minX() || pos.getX() == bounds.maxX()
                    || pos.getZ() == bounds.minZ() || pos.getZ() == bounds.maxZ();
            if (onSide) {
                // Vanilla's comparator update: horizontal neighbours, and through a solid block one further.
                level.updateNeighbourForOutputSignal(pos, block);
            }
        }
    }

    private int getBlockCount() {
        return isController() ? width * width * length : 1;
    }

    private void discardStorage() {
        if (storage != null) {
            storage.invalidate();
        }
        storage = null;
        inventory = null;
    }

    /** Hands this former controller's contents to the new controller and retires this storage. */
    private void transferStorageTo(BlockPos newController) {
        if (storage == null || level == null) {
            return;
        }
        List<ItemStack> contents = storage.drain();
        discardStorage();
        if (contents.isEmpty()) {
            return;
        }
        if (level.getBlockEntity(newController) instanceof TypedItemVaultBlockEntity target) {
            target.getOrCreateStorage().addAllUncapped(contents);
        } else {
            dropItems(level, worldPosition, contents);
        }
    }

    @Override
    public void clearContent() {
        if (storage != null) {
            storage.drain();
        }
    }

    // ---- structure ----

    /** Positions of every part of this controller's structure. */
    public List<BlockPos> getPartPositions() {
        List<BlockPos> positions = new ArrayList<>(width * width * length);
        Axis axis = getMainConnectionAxis();
        for (int l = 0; l < length; l++) {
            for (int a = 0; a < width; a++) {
                for (int b = 0; b < width; b++) {
                    positions.add(switch (axis) {
                        case X -> worldPosition.offset(l, a, b);
                        case Y -> worldPosition.offset(a, l, b);
                        case Z -> worldPosition.offset(a, b, l);
                    });
                }
            }
        }
        return positions;
    }

    /**
     * Turns freshly placed vault blocks into one structure of exactly this shape, without Create's connectivity
     * search, and fills it with {@code contents} (which the caller has checked fit). Used by in-world upgrades: the
     * blocks must have been placed with {@link Block#UPDATE_MOVE_BY_PISTON} so they didn't form on their own.
     *
     * @return false if a part isn't a vault block entity; nothing is filled then.
     */
    public static boolean formExactStructure(Level level, BlockPos controllerPos, int width, int length,
                                             List<BlockPos> parts, List<ItemStack> contents) {
        if (!(level.getBlockEntity(controllerPos) instanceof TypedItemVaultBlockEntity controllerBE)) {
            return false;
        }
        List<TypedItemVaultBlockEntity> others = new ArrayList<>(parts.size());
        for (BlockPos part : parts) {
            if (part.equals(controllerPos)) {
                continue;
            }
            if (!(level.getBlockEntity(part) instanceof TypedItemVaultBlockEntity partBE)) {
                return false;
            }
            others.add(partBE);
        }
        for (TypedItemVaultBlockEntity partBE : others) {
            partBE.updateConnectivity = false;
            partBE.lastKnownPos = partBE.worldPosition;
            partBE.controller = controllerPos; // set directly: setController would move contents around
            partBE.invalidateCapabilities();
            partBE.setChanged();
            partBE.sendData();
        }
        controllerBE.updateConnectivity = false;
        controllerBE.lastKnownPos = controllerPos;
        controllerBE.controller = null;
        controllerBE.width = width;
        controllerBE.length = length;
        controllerBE.notifyMultiUpdated(); // LARGE, capacity, capabilities
        controllerBE.getOrCreateStorage().addAllUncapped(contents);
        controllerBE.sendData();
        return true;
    }

    /** Client side, controller only: stored types from the last synced summary. */
    public long getSyncedTypeCount() {
        return clientTypes;
    }

    /** Client side, controller only: used units from the last synced summary. */
    public long getSyncedUsedUnits() {
        return clientUnits;
    }

    /** Identifies the whole structure, so packagers on different parts count as one inventory. */
    @Nullable
    public InventoryIdentifier getInventoryIdentifier() {
        TypedItemVaultBlockEntity controllerBE = getControllerBE();
        if (controllerBE == null) {
            return null;
        }
        List<BlockPos> parts = controllerBE.getPartPositions();
        return new InventoryIdentifier.Bounds(BoundingBox.fromCorners(parts.getFirst(), parts.getLast()));
    }

    /**
     * Takes a structure apart when one of its blocks is removed or turned: takes the contents out of the controller,
     * splits the structure, lets the remaining blocks re-form at once, then puts the contents back into the resulting
     * structures (in block order, up to their caps). Whatever doesn't fit drops at {@code dropPos}.
     *
     * @param beforeReform runs after the split and before re-forming (e.g. to turn the wrenched block)
     */
    static void dissolveStructure(Level level, TypedItemVaultBlockEntity part, BlockPos dropPos, Runnable beforeReform) {
        TypedItemVaultBlockEntity controllerBE = part.getControllerBE();
        List<BlockPos> positions = controllerBE != null ? controllerBE.getPartPositions() : List.of(part.getBlockPos());
        List<ItemStack> contents = new ArrayList<>();
        if (controllerBE != null && controllerBE.storage != null) {
            contents.addAll(controllerBE.storage.drain());
            if (controllerBE.isRemoved()) {
                controllerBE.discardStorage();
            }
        }

        ConnectivityHandler.splitMulti(part);
        beforeReform.run();

        BlockEntityType<?> type = part.getType();
        for (BlockPos pos : positions) {
            TypedItemVaultBlockEntity remaining = ConnectivityHandler.partAt(type, level, pos);
            if (remaining != null && remaining.isController() && remaining.updateConnectivity) {
                remaining.updateConnectivity();
            }
        }
        if (contents.isEmpty()) {
            return;
        }

        Set<TypedItemVaultBlockEntity> targets = new LinkedHashSet<>();
        for (BlockPos pos : positions) {
            TypedItemVaultBlockEntity remaining = ConnectivityHandler.partAt(type, level, pos);
            TypedItemVaultBlockEntity target = remaining == null ? null : remaining.getControllerBE();
            if (target != null && !target.isRemoved()) {
                targets.add(target);
            }
        }
        List<ItemStack> overflow = new ArrayList<>();
        for (ItemStack stack : contents) {
            for (TypedItemVaultBlockEntity target : targets) {
                if (stack.isEmpty()) {
                    break;
                }
                stack.shrink(target.getOrCreateStorage().insert(stack, false));
            }
            if (!stack.isEmpty()) {
                overflow.add(stack);
            }
        }
        dropItems(level, dropPos, overflow);
    }

    /** Drops items as entities of at most one max stack each. */
    static void dropItems(Level level, BlockPos pos, List<ItemStack> stacks) {
        for (ItemStack stack : stacks) {
            while (!stack.isEmpty()) {
                Block.popResource(level, pos, stack.split(stack.getMaxStackSize()));
            }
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
    public TypedItemVaultBlockEntity getControllerBE() {
        if (isController()) {
            return this;
        }
        if (level == null) {
            return null;
        }
        BlockEntity be = level.getBlockEntity(controller);
        return be instanceof TypedItemVaultBlockEntity vault ? vault : null;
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
        if (!controller.equals(worldPosition)) {
            // Absorbed into another structure: its controller takes over the contents.
            transferStorageTo(controller);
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
        // A former controller keeps its contents, possibly overfull, until the structure re-forms.
        lastComparatorSignal = -1; // its surface changed
        updateCapacity();

        BlockState state = getBlockState();
        if (TypedItemVaultBlock.isVault(state)) {
            level.setBlock(worldPosition, state.setValue(TypedItemVaultBlock.LARGE, false), 22);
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
        if (level != null && TypedItemVaultBlock.isVault(state)) {
            level.setBlock(worldPosition, state.setValue(TypedItemVaultBlock.LARGE, width > 2), 6);
        }
        lastComparatorSignal = -1; // the structure's surface changed
        updateCapacity();
        invalidateCapabilities();
        setChanged();
    }

    @Override
    public Axis getMainConnectionAxis() {
        Axis axis = TypedItemVaultBlock.getVaultBlockAxis(getBlockState());
        return axis != null ? axis : Axis.Z;
    }

    @Override
    public int getMaxLength(Axis longAxis, int width) {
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

    @Override
    public boolean hasInventory() {
        return true;
    }

    // ---- goggles ----

    /** Types used, type limit, units used, unit limit. */
    private long[] storageSummary() {
        if (storage != null) {
            return new long[]{storage.typeCount(), storage.typeCapacity(), storage.usedUnits(), storage.unitCapacity()};
        }
        VaultCapacity perBlock = VaultCapacity.of(getBlockState());
        long blocks = getBlockCount();
        return new long[]{0, blocks * perBlock.types(), 0, blocks * perBlock.units()};
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        TypedItemVaultBlockEntity controllerBE = getControllerBE();
        if (controllerBE == null) {
            return false;
        }
        new LangBuilder(CreateSturdyStorage.MODID).translate("gui.goggles.storage_info").forGoggles(tooltip);
        new LangBuilder(CreateSturdyStorage.MODID).translate("gui.goggles.type_capacity")
                .style(ChatFormatting.GRAY).forGoggles(tooltip);
        usageLine(controllerBE.clientTypes, controllerBE.clientTypeCapacity).forGoggles(tooltip, 1);
        new LangBuilder(CreateSturdyStorage.MODID).translate("gui.goggles.unit_capacity")
                .style(ChatFormatting.GRAY).forGoggles(tooltip);
        usageLine(controllerBE.clientUnits, controllerBE.clientUnitCapacity).forGoggles(tooltip, 1);
        return true;
    }

    private static LangBuilder usageLine(long used, long capacity) {
        int percent = capacity > 0 ? (int) Math.min(100, used * 100 / capacity) : (used > 0 ? 100 : 0);
        ChatFormatting color = percent <= 50 ? ChatFormatting.GREEN
                : percent <= 70 ? ChatFormatting.YELLOW
                : percent <= 90 ? ChatFormatting.GOLD
                : ChatFormatting.RED;
        String usedLabel = String.format(Locale.ROOT, "%,d", used);
        String capacityLabel = String.format(Locale.ROOT, "%,d", capacity);
        String percentLabel = String.format(Locale.ROOT, " (%d%%)", percent);
        return new LangBuilder(CreateSturdyStorage.MODID).text(color, usedLabel)
                .text(11184810, " / ")
                .text(5592405, capacityLabel)
                .text(color, percentLabel);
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
            if (isController() && tag.contains(TAG_SUMMARY, Tag.TAG_LONG_ARRAY)) {
                long[] summary = tag.getLongArray(TAG_SUMMARY);
                if (summary.length == 4) {
                    clientTypes = summary[0];
                    clientTypeCapacity = summary[1];
                    clientUnits = summary[2];
                    clientUnitCapacity = summary[3];
                }
            }
            if (level != null && (!Objects.equals(controllerBefore, controller) ||
                    prevWidth != width || prevLength != length)) {
                level.setBlocksDirty(getBlockPos(), Blocks.AIR.defaultBlockState(), getBlockState());
            }
            return;
        }

        if (isController() && (storage != null || tag.contains(TAG_ITEMS, Tag.TAG_LIST))) {
            // A missing list means empty (write() skips it), so a reload over existing contents clears them.
            getOrCreateStorage().load(tag.getList(TAG_ITEMS, Tag.TAG_COMPOUND), registries);
        }
        updateCapacity();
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
        // Clients only get the fill summary, for the goggles.
        if (clientPacket && isController()) {
            tag.putLongArray(TAG_SUMMARY, storageSummary());
        }
        // Contents are saved by the controller only and never sent to the client.
        if (!clientPacket && isController() && storage != null && !storage.isEmpty()) {
            tag.put(TAG_ITEMS, storage.save(registries));
        }
        super.write(tag, registries, clientPacket);
    }
}
