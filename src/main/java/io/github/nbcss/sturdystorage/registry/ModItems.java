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

    public static final List<DeferredItem<TypedItemVaultItem>> VAULTS =
            List.of(REINFORCED_VAULT, SHINY_VAULT, BRASS_VAULT, STURDY_VAULT);

    public static final DeferredItem<Item> REINFORCED_VAULT_UPGRADE = REGISTER.registerSimpleItem("reinforced_vault_upgrade");
    public static final DeferredItem<Item> SHINY_VAULT_UPGRADE = REGISTER.registerSimpleItem("shiny_vault_upgrade");
    public static final DeferredItem<Item> BRASS_VAULT_UPGRADE = REGISTER.registerSimpleItem("brass_vault_upgrade");
    public static final DeferredItem<Item> STURDY_VAULT_UPGRADE = REGISTER.registerSimpleItem("sturdy_vault_upgrade");

    public static final List<DeferredItem<Item>> VAULT_UPGRADES =
            List.of(REINFORCED_VAULT_UPGRADE, SHINY_VAULT_UPGRADE, BRASS_VAULT_UPGRADE, STURDY_VAULT_UPGRADE);

    private static DeferredItem<TypedItemVaultItem> vault(DeferredBlock<TypedItemVaultBlock> block) {
        return REGISTER.register(block.getId().getPath(), () -> new TypedItemVaultItem(block.get(), new Item.Properties()));
    }

    private ModItems() {
    }
}
