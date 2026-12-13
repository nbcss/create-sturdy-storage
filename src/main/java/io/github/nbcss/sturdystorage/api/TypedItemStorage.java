package io.github.nbcss.sturdystorage.api;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Storage keyed by item type, limited both by how many types it holds and by units of weight, where an item weighs
 * {@code ceil(64 / maxStackSize)} units. Compat code (threshold switch, display links, packager unpacking) works against
 * this interface, so new storage blocks only need to provide one through {@link Provider}.
 */
public interface TypedItemStorage {

    /** Distinct item types stored. */
    int typeCount();

    long typeCapacity();

    long usedUnits();

    long unitCapacity();

    /** Visits every stored type with its stack (shared: read only) and the units it takes up. */
    void forEachType(TypeVisitor visitor);

    /** Inserts every stack, or none if they don't all fit. */
    boolean insertAll(List<ItemStack> stacks, boolean simulate);

    /** How full the given amounts would make this storage (0–1): the fuller of the type and unit limits. */
    default double fillFraction(long types, long units) {
        return Math.max(fraction(types, typeCapacity()), fraction(units, unitCapacity()));
    }

    /** Vanilla-style comparator signal (0–15) for the current fill. */
    default int comparatorSignal() {
        double fill = fillFraction(typeCount(), usedUnits());
        return fill <= 0 ? 0 : (int) Math.floor(fill * 14) + 1;
    }

    private static double fraction(long used, long capacity) {
        if (used <= 0) {
            return 0;
        }
        return capacity <= 0 ? 1 : Math.min(1, (double) used / capacity);
    }

    /** The storage behind the block entity at {@code pos}, or null if there is none or it isn't available (client). */
    @Nullable
    static TypedItemStorage at(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof Provider provider ? provider.getTypedItemStorage() : null;
    }

    /** Whether the block entity at {@code pos} is backed by a typed item storage. Works on both sides. */
    static boolean isProvidedAt(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof Provider;
    }

    @FunctionalInterface
    interface TypeVisitor {
        void visit(ItemStack stack, long units);
    }

    /**
     * Implemented by block entities backed by a typed item storage, and by item handlers over one. An item handler that
     * implements it holds one whole type per slot, which may be more than a stack, and extracts at most a stack at a
     * time.
     */
    interface Provider {
        /** Null when the storage isn't available here, e.g. on the client or while a multiblock's controller is unloaded. */
        @Nullable
        TypedItemStorage getTypedItemStorage();
    }
}
