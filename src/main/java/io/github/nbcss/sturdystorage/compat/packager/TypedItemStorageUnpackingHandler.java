package io.github.nbcss.sturdystorage.compat.packager;

import com.simibubi.create.api.packager.unpacking.UnpackingHandler;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import io.github.nbcss.sturdystorage.api.TypedItemStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Unpacks a package into a {@link TypedItemStorage} all at once: either every item fits, or the package is refused.
 * Register it for each block whose block entity is a {@link TypedItemStorage.Provider}.
 */
public enum TypedItemStorageUnpackingHandler implements UnpackingHandler {
    INSTANCE;

    @Override
    public boolean unpack(Level level, BlockPos pos, BlockState state, Direction side, List<ItemStack> items,
                          @Nullable PackageOrderWithCrafts orderContext, boolean simulate) {
        TypedItemStorage storage = TypedItemStorage.at(level, pos);
        return storage != null && storage.insertAll(items, simulate);
    }
}
