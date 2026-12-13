package io.github.nbcss.sturdystorage.registry;

import io.github.nbcss.sturdystorage.CreateSturdyStorage;
import io.github.nbcss.sturdystorage.content.vault.TypedItemVaultBlock;
import io.github.nbcss.sturdystorage.content.vault.TypedItemVaultBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ModBlockEntityTypes {

    public static final DeferredRegister<BlockEntityType<?>> REGISTER =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateSturdyStorage.MODID);

    /**
     * One type per vault tier, keyed by the block's registry name. Create's connectivity only merges parts of the same
     * type, so different tiers never join into one structure.
     */
    public static final Map<String, DeferredHolder<BlockEntityType<?>, BlockEntityType<TypedItemVaultBlockEntity>>> VAULTS =
            new LinkedHashMap<>();

    static {
        for (DeferredBlock<TypedItemVaultBlock> block : ModBlocks.VAULTS) {
            String name = block.getId().getPath();
            VAULTS.put(name, vault(name, block));
        }
    }

    @SuppressWarnings("DataFlowIssue")
    private static DeferredHolder<BlockEntityType<?>, BlockEntityType<TypedItemVaultBlockEntity>> vault(
            String name, DeferredBlock<TypedItemVaultBlock> block) {
        return REGISTER.register(name, () -> BlockEntityType.Builder
                .of((pos, state) -> new TypedItemVaultBlockEntity(
                        ((TypedItemVaultBlock) state.getBlock()).getBlockEntityType(), pos, state), block.get())
                .build(null));
    }

    private ModBlockEntityTypes() {
    }
}
