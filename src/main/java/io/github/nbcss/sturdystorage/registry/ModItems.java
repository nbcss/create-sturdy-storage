package io.github.nbcss.sturdystorage.registry;

import io.github.nbcss.sturdystorage.CreateSturdyStorage;
import io.github.nbcss.sturdystorage.content.vault.TypedItemVaultBlock;
import io.github.nbcss.sturdystorage.content.vault.TypedItemVaultItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

public final class ModItems {

    public static final DeferredRegister.Items REGISTER = DeferredRegister.createItems(CreateSturdyStorage.MODID);

    public static final DeferredItem<TypedItemVaultItem> REINFORCED_VAULT = vault(ModBlocks.REINFORCED_VAULT);
    public static final DeferredItem<TypedItemVaultItem> SHINY_VAULT = vault(ModBlocks.SHINY_VAULT);
    public static final DeferredItem<TypedItemVaultItem> BRASS_VAULT = vault(ModBlocks.BRASS_VAULT);
    public static final DeferredItem<TypedItemVaultItem> STURDY_VAULT = vault(ModBlocks.STURDY_VAULT);

    /** Every vault tier, lowest first. */
    public static final List<DeferredItem<TypedItemVaultItem>> VAULTS =
            List.of(REINFORCED_VAULT, SHINY_VAULT, BRASS_VAULT, STURDY_VAULT);

    private static DeferredItem<TypedItemVaultItem> vault(DeferredBlock<TypedItemVaultBlock> block) {
        return REGISTER.register(block.getId().getPath(), () -> new TypedItemVaultItem(block.get(), new Item.Properties()));
    }

    private ModItems() {
    }
}
