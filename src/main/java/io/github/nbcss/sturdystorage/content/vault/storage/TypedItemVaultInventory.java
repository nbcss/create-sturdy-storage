package io.github.nbcss.sturdystorage.content.vault.storage;

import io.github.nbcss.sturdystorage.api.TypedItemStorage;
import com.simibubi.create.foundation.blockEntity.behaviour.inventory.VersionedInventoryWrapper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;

/**
 * {@code IItemHandler} view of a TypedItemVault
 */
public class TypedItemVaultInventory extends VersionedInventoryWrapper implements TypedItemStorage.Provider {

    private final TypedItemVault storage;

    public TypedItemVaultInventory(TypedItemVault storage) {
        // The wrapped handler is never used: every method below goes to the storage.
        super(new ItemStackHandler(0));
        this.storage = storage;
    }

    @Override
    public TypedItemStorage getTypedItemStorage() {
        return storage;
    }

    @Override
    public int getSlots() {
        return storage.isValid() ? storage.slotCount() + 1 : 0;
    }

    @Override
    public @NotNull ItemStack getStackInSlot(int slot) {
        return storage.getStackInSlot(slot);
    }

    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        int accepted = storage.insertIntoSlot(slot, stack, simulate);
        if (accepted == 0) {
            return stack;
        }
        return accepted >= stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - accepted);
    }

    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
        return storage.extractFromSlot(slot, amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        return storage.getSlotLimit(slot);
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return storage.isValid();
    }

    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        storage.setStackInSlot(slot, stack);
    }
}
