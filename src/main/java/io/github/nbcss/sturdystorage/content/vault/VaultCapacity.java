package io.github.nbcss.sturdystorage.content.vault;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.nbcss.sturdystorage.CreateSturdyStorage;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * How much one vault block adds to its structure: {@code types} distinct item types and {@code units} units of weight
 * (one item weighs {@code ceil(64 / maxStackSize)} units). A structure's limits are the per-block values times its
 * number of blocks.
 * <p>
 * Set per block through the {@code createsturdystorage:vault_capacity} data map, so data packs can retune a tier:
 * {@code data/<namespace>/data_maps/block/vault_capacity.json}. Changes apply on {@code /reload}; a vault left over its
 * new limits refuses inserts until enough is taken out.
 */
public record VaultCapacity(int types, int units) {

    /** Used when a vault block has no data map entry (e.g. a data pack removed it). */
    public static final VaultCapacity FALLBACK = new VaultCapacity(20, 2560);

    public static final Codec<VaultCapacity> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ExtraCodecs.NON_NEGATIVE_INT.fieldOf("types").forGetter(VaultCapacity::types),
            ExtraCodecs.NON_NEGATIVE_INT.fieldOf("units").forGetter(VaultCapacity::units)
    ).apply(instance, VaultCapacity::new));

    public static final DataMapType<Block, VaultCapacity> DATA_MAP = DataMapType
            .builder(CreateSturdyStorage.id("vault_capacity"), Registries.BLOCK, CODEC)
            .synced(CODEC, false)
            .build();

    /** Bumped whenever block data maps reload, so loaded vaults know to recompute their limits. */
    private static final AtomicInteger GENERATION = new AtomicInteger();

    public static VaultCapacity of(BlockState state) {
        VaultCapacity capacity = state.getBlockHolder().getData(DATA_MAP);
        return capacity != null ? capacity : FALLBACK;
    }

    public static int generation() {
        return GENERATION.get();
    }

    public static void onDataMapsUpdated(DataMapsUpdatedEvent event) {
        if (event.getRegistryKey() == Registries.BLOCK) {
            GENERATION.incrementAndGet();
        }
    }
}
