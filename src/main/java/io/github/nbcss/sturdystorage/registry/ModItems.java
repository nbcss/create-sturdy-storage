package io.github.nbcss.sturdystorage.registry;

import io.github.nbcss.sturdystorage.CreateSturdyStorage;
import io.github.nbcss.sturdystorage.content.vault.SturdyVaultItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {

    public static final DeferredRegister.Items REGISTER = DeferredRegister.createItems(CreateSturdyStorage.MODID);

    public static final DeferredItem<SturdyVaultItem> STURDY_VAULT = REGISTER.register("sturdy_vault",
            () -> new SturdyVaultItem(ModBlocks.STURDY_VAULT.get(), new Item.Properties()));

    private ModItems() {
    }
}
