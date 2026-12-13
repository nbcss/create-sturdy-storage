package io.github.nbcss.sturdystorage.content.vault.storage;

import io.github.nbcss.sturdystorage.CreateSturdyStorage;
import it.unimi.dsi.fastutil.Hash;
import it.unimi.dsi.fastutil.ints.IntRBTreeSet;
import it.unimi.dsi.fastutil.ints.IntSortedSet;
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenCustomHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenCustomHashMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;


public final class SturdyStorage {

    private static final Hash.Strategy<ItemStack> ITEM_TYPE = new Hash.Strategy<>() {
        @Override
        public int hashCode(ItemStack stack) {
            return stack == null ? 0 : ItemStack.hashItemAndComponents(stack);
        }

        @Override
        public boolean equals(ItemStack a, ItemStack b) {
            return a == b || (a != null && b != null && ItemStack.isSameItemSameComponents(a, b));
        }
    };

    /** Keys are the entries' own stacks; their counts change, which is fine because the hash ignores counts. */
    private final Object2ObjectOpenCustomHashMap<ItemStack, Entry> byType = new Object2ObjectOpenCustomHashMap<>(ITEM_TYPE);
    private Entry[] slots = new Entry[8];
    /** Highest used slot index + 1. */
    private int slotCount;
    /** Free slot indices below {@link #slotCount}. */
    private final IntSortedSet holes = new IntRBTreeSet();

    private long usedUnits;
    private long unitCapacity;
    private long typeCapacity;
    private boolean valid = true;
    private Runnable changeListener = () -> {
    };

    /** Starts with no capacity; the owner sets it with {@link #setCapacity}. */
    public SturdyStorage() {
    }

    // ---- capacity and state ----

    /** Sets the structure's limits. Lowering them below what is stored leaves the storage overfull. */
    public void setCapacity(long units, long types) {
        unitCapacity = Math.max(0, units);
        typeCapacity = Math.max(0, types);
    }

    public void setChangeListener(Runnable listener) {
        this.changeListener = listener;
    }

    public void invalidate() {
        valid = false;
    }

    public boolean isValid() {
        return valid;
    }

    public int typeCount() {
        return byType.size();
    }

    public long typeCapacity() {
        return typeCapacity;
    }

    public long usedUnits() {
        return usedUnits;
    }

    public long unitCapacity() {
        return unitCapacity;
    }

    public long freeUnits() {
        return Math.max(0, unitCapacity - usedUnits);
    }

    public boolean isEmpty() {
        return byType.isEmpty();
    }

    public int slotCount() {
        return slotCount;
    }

    public int comparatorSignal() {
        double fill = fillFraction(byType.size(), usedUnits);
        return fill <= 0 ? 0 : (int) Math.floor(fill * 14) + 1;
    }

    /** How full the given amounts would make this storage (0–1): the fuller of the type and unit limits. */
    public double fillFraction(long types, long units) {
        return Math.max(fraction(types, typeCapacity), fraction(units, unitCapacity));
    }

    /** Visits every stored type with its stack (shared: read only) and the units it takes up. */
    public void forEachType(TypeVisitor visitor) {
        for (int i = 0; i < slotCount; i++) {
            Entry entry = slots[i];
            if (entry != null) {
                visitor.visit(entry.stack, (long) entry.stack.getCount() * entry.unitsPerItem);
            }
        }
    }

    @FunctionalInterface
    public interface TypeVisitor {
        void visit(ItemStack stack, long units);
    }

    private static double fraction(long used, long capacity) {
        if (used <= 0) {
            return 0;
        }
        return capacity <= 0 ? 1 : Math.min(1, (double) used / capacity);
    }

    public static int unitsPerItem(ItemStack stack) {
        return Math.ceilDiv(64, Math.max(1, stack.getMaxStackSize()));
    }

    // ---- slot view ----

    /** The stored stack in a slot (shared, not a copy: callers must not modify it), or empty. */
    public ItemStack getStackInSlot(int slot) {
        Entry entry = entryAt(slot);
        return entry == null ? ItemStack.EMPTY : entry.stack;
    }

    /**
     * How many items a slot could hold: for a stored type, its count plus what still fits; for an empty slot, how many
     * 64-stack items would fit as a new type.
     */
    public int getSlotLimit(int slot) {
        if (!valid) {
            return 0;
        }
        Entry entry = entryAt(slot);
        if (entry != null) {
            return clampToInt(entry.stack.getCount() + freeUnits() / entry.unitsPerItem);
        }
        return byType.size() < typeCapacity ? clampToInt(freeUnits()) : 0;
    }

    /**
     * Inserts into a slot with {@code IItemHandler} rules: the slot must hold the same type, or be empty while the type
     * isn't stored in another slot. Returns the number of items accepted.
     */
    public int insertIntoSlot(int slot, ItemStack stack, boolean simulate) {
        if (!valid || stack.isEmpty() || slot < 0 || slot > slotCount) {
            return 0;
        }
        Entry entry = entryAt(slot);
        if (entry != null) {
            if (!ITEM_TYPE.equals(entry.stack, stack)) {
                return 0;
            }
            return grow(entry, stack.getCount(), simulate);
        }
        if (byType.containsKey(stack)) {
            return 0; // stored elsewhere; insertItemStacked-style callers will reach that slot
        }
        return addNewType(stack, stack.getCount(), slot, simulate);
    }

    /** Extracts up to {@code amount}, but at most one max stack, from a slot. */
    public ItemStack extractFromSlot(int slot, int amount, boolean simulate) {
        if (!valid || amount <= 0) {
            return ItemStack.EMPTY;
        }
        Entry entry = entryAt(slot);
        if (entry == null) {
            return ItemStack.EMPTY;
        }
        int count = entry.stack.getCount();
        int extracted = Math.min(amount, Math.min(count, entry.stack.getMaxStackSize()));
        if (extracted <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack result = entry.stack.copyWithCount(extracted);
        if (!simulate) {
            shrink(entry, extracted);
            changed();
        }
        return result;
    }

    /**
     * Replaces a slot's contents, ignoring the caps (the storage may become overfull, but no items are deleted). If the
     * type is already stored in another slot, the items join that slot instead.
     */
    public void setStackInSlot(int slot, ItemStack stack) {
        if (!valid || slot < 0 || slot > slotCount) {
            return;
        }
        Entry current = entryAt(slot);
        if (current != null) {
            removeEntry(current);
        }
        if (!stack.isEmpty()) {
            Entry existing = byType.get(stack);
            if (existing != null) {
                setCount(existing, existing.stack.getCount() + stack.getCount());
            } else {
                placeEntry(new Entry(stack.copy()), slot);
            }
        }
        changed();
    }

    // ---- bulk operations ----

    /** Inserts into whichever slot fits, up to the caps. Returns the number of items accepted. */
    public int insert(ItemStack stack, boolean simulate) {
        if (!valid || stack.isEmpty()) {
            return 0;
        }
        Entry entry = byType.get(stack);
        if (entry != null) {
            return grow(entry, stack.getCount(), simulate);
        }
        return addNewType(stack, stack.getCount(), freeSlot(), simulate);
    }

    /**
     * Inserts all stacks or none of them (used for unpacking packages). The stacks are not modified.
     */
    public boolean insertAll(List<ItemStack> stacks, boolean simulate) {
        if (!valid) {
            return false;
        }
        Object2IntLinkedOpenCustomHashMap<ItemStack> counts = new Object2IntLinkedOpenCustomHashMap<>(ITEM_TYPE);
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty()) {
                counts.addTo(stack, stack.getCount());
            }
        }
        if (counts.isEmpty()) {
            return true;
        }

        int newTypes = 0;
        long neededUnits = 0;
        for (var e : counts.object2IntEntrySet()) {
            if (!byType.containsKey(e.getKey())) {
                newTypes++;
            }
            neededUnits += (long) e.getIntValue() * unitsPerItem(e.getKey());
        }
        if (byType.size() + newTypes > typeCapacity || neededUnits > freeUnits()) {
            return false;
        }
        if (simulate) {
            return true;
        }

        for (var e : counts.object2IntEntrySet()) {
            Entry entry = byType.get(e.getKey());
            if (entry != null) {
                setCount(entry, entry.stack.getCount() + e.getIntValue());
            } else {
                placeEntry(new Entry(e.getKey().copyWithCount(e.getIntValue())), freeSlot());
            }
        }
        changed();
        return true;
    }

    /** Adds stacks ignoring the caps (used when structures merge, where the caps are about to grow). */
    public void addAllUncapped(List<ItemStack> stacks) {
        if (!valid || stacks.isEmpty()) {
            return;
        }
        for (ItemStack stack : stacks) {
            addUncappedSilently(stack);
        }
        changed();
    }

    /** Removes and returns everything, in slot order. */
    public List<ItemStack> drain() {
        List<ItemStack> contents = new ArrayList<>(byType.size());
        for (int i = 0; i < slotCount; i++) {
            if (slots[i] != null) {
                contents.add(slots[i].stack);
            }
        }
        if (contents.isEmpty()) {
            return contents;
        }
        byType.clear();
        Arrays.fill(slots, 0, slotCount, null);
        slotCount = 0;
        holes.clear();
        usedUnits = 0;
        changed();
        return contents;
    }

    // ---- persistence ----

    public ListTag save(HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (int i = 0; i < slotCount; i++) {
            if (slots[i] != null) {
                list.add(SturdyStorageCodec.encode(slots[i].stack, registries));
            }
        }
        return list;
    }

    /** Replaces the contents with a saved list, without firing the change listener. */
    public void load(ListTag list, HolderLookup.Provider registries) {
        byType.clear();
        Arrays.fill(slots, null);
        slotCount = 0;
        holes.clear();
        usedUnits = 0;
        for (Tag tag : list) {
            ItemStack stack = SturdyStorageCodec.decode(tag, registries);
            if (stack.isEmpty()) {
                CreateSturdyStorage.LOGGER.warn("Dropping unreadable Sturdy Vault entry: {}", tag);
                continue;
            }
            addUncappedSilently(stack);
        }
    }

    // ---- internals ----

    @Nullable
    private Entry entryAt(int slot) {
        return slot >= 0 && slot < slotCount ? slots[slot] : null;
    }

    private int grow(Entry entry, int count, boolean simulate) {
        int accepted = (int) Math.min(count, freeUnits() / entry.unitsPerItem);
        if (accepted > 0 && !simulate) {
            setCount(entry, entry.stack.getCount() + accepted);
            changed();
        }
        return accepted;
    }

    private int addNewType(ItemStack type, int count, int slot, boolean simulate) {
        if (byType.size() >= typeCapacity) {
            return 0;
        }
        int accepted = (int) Math.min(count, freeUnits() / unitsPerItem(type));
        if (accepted > 0 && !simulate) {
            placeEntry(new Entry(type.copyWithCount(accepted)), slot);
            changed();
        }
        return accepted;
    }

    private void addUncappedSilently(ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        Entry entry = byType.get(stack);
        if (entry != null) {
            setCount(entry, entry.stack.getCount() + stack.getCount());
        } else {
            placeEntry(new Entry(stack.copy()), freeSlot());
        }
    }

    private void shrink(Entry entry, int amount) {
        int remaining = entry.stack.getCount() - amount;
        if (remaining <= 0) {
            // Remove before the count reaches 0: an empty stack no longer hashes as its item type.
            removeEntry(entry);
        } else {
            setCount(entry, remaining);
        }
    }

    private void setCount(Entry entry, int count) {
        usedUnits += (long) (count - entry.stack.getCount()) * entry.unitsPerItem;
        entry.stack.setCount(count);
    }

    private int freeSlot() {
        return holes.isEmpty() ? slotCount : holes.firstInt();
    }

    private void placeEntry(Entry entry, int slot) {
        if (slot >= slots.length) {
            slots = Arrays.copyOf(slots, Math.max(slots.length * 2, slot + 1));
        }
        if (slot >= slotCount) {
            for (int i = slotCount; i < slot; i++) {
                holes.add(i);
            }
            slotCount = slot + 1;
        } else {
            holes.remove(slot);
        }
        entry.slot = slot;
        slots[slot] = entry;
        byType.put(entry.stack, entry);
        usedUnits += (long) entry.stack.getCount() * entry.unitsPerItem;
    }

    private void removeEntry(Entry entry) {
        byType.remove(entry.stack);
        usedUnits -= (long) entry.stack.getCount() * entry.unitsPerItem;
        slots[entry.slot] = null;
        if (entry.slot == slotCount - 1) {
            slotCount--;
            while (slotCount > 0 && slots[slotCount - 1] == null) {
                slotCount--;
                holes.remove(slotCount);
            }
        } else {
            holes.add(entry.slot);
        }
    }

    private void changed() {
        changeListener.run();
    }

    private static int clampToInt(long value) {
        return (int) Math.min(Integer.MAX_VALUE, value);
    }

    private static final class Entry {
        /** Owned by the storage; its count is the stored amount and may exceed the max stack size. */
        final ItemStack stack;
        final int unitsPerItem;
        int slot;

        Entry(ItemStack stack) {
            this.stack = stack;
            this.unitsPerItem = unitsPerItem(stack);
        }
    }
}
