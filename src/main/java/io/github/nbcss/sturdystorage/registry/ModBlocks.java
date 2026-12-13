package io.github.nbcss.sturdystorage.registry;

import io.github.nbcss.sturdystorage.CreateSturdyStorage;
import io.github.nbcss.sturdystorage.content.vault.SturdyVaultBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {

    public static final DeferredRegister.Blocks REGISTER = DeferredRegister.createBlocks(CreateSturdyStorage.MODID);

    public static final DeferredBlock<SturdyVaultBlock> STURDY_VAULT = REGISTER.register("sturdy_vault",
            () -> new SturdyVaultBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.GOLD_BLOCK)
                    .mapColor(MapColor.TERRACOTTA_GRAY)
                    .sound(SoundType.NETHERITE_BLOCK)
                    .explosionResistance(1200)));

    private ModBlocks() {
    }
}
