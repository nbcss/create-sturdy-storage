package io.github.nbcss.sturdystorage.registry;

import io.github.nbcss.sturdystorage.CreateSturdyStorage;
import io.github.nbcss.sturdystorage.content.vault.TypedItemVaultBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

public final class ModBlocks {

    public static final DeferredRegister.Blocks REGISTER = DeferredRegister.createBlocks(CreateSturdyStorage.MODID);

    public static final DeferredBlock<TypedItemVaultBlock> REINFORCED_VAULT =
            vault("reinforced_vault", MapColor.METAL);
    public static final DeferredBlock<TypedItemVaultBlock> SHINY_VAULT =
            vault("shiny_vault", MapColor.GOLD);
    public static final DeferredBlock<TypedItemVaultBlock> BRASS_VAULT =
            vault("brass_vault", MapColor.TERRACOTTA_YELLOW);
    public static final DeferredBlock<TypedItemVaultBlock> STURDY_VAULT =
            vault("sturdy_vault", MapColor.TERRACOTTA_GRAY);

    /** Every vault tier, lowest first. */
    public static final List<DeferredBlock<TypedItemVaultBlock>> VAULTS =
            List.of(REINFORCED_VAULT, SHINY_VAULT, BRASS_VAULT, STURDY_VAULT);

    private static DeferredBlock<TypedItemVaultBlock> vault(String name, MapColor color) {
        return REGISTER.register(name, () -> new TypedItemVaultBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.GOLD_BLOCK)
                .mapColor(color)
                .sound(SoundType.NETHERITE_BLOCK)
                .explosionResistance(1200),
                () -> ModBlockEntityTypes.VAULTS.get(name).get()));
    }

    private ModBlocks() {
    }
}
