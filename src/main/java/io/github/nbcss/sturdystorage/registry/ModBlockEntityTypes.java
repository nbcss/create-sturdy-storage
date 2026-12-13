package io.github.nbcss.sturdystorage.registry;

import io.github.nbcss.sturdystorage.CreateSturdyStorage;
import io.github.nbcss.sturdystorage.content.vault.SturdyVaultBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntityTypes {

    public static final DeferredRegister<BlockEntityType<?>> REGISTER =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateSturdyStorage.MODID);

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SturdyVaultBlockEntity>> STURDY_VAULT =
            REGISTER.register("sturdy_vault", () -> BlockEntityType.Builder
                    .of((pos, state) -> new SturdyVaultBlockEntity(ModBlockEntityTypes.STURDY_VAULT.get(), pos, state),
                            ModBlocks.STURDY_VAULT.get())
                    .build(null));

    private ModBlockEntityTypes() {
    }
}
