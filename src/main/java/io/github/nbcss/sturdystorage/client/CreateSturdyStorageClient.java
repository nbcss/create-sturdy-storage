package io.github.nbcss.sturdystorage.client;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import com.simibubi.create.CreateClient;
import com.simibubi.create.foundation.block.connected.CTModel;
import io.github.nbcss.sturdystorage.CreateSturdyStorage;
import io.github.nbcss.sturdystorage.registry.ModBlocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;


@Mod(value = CreateSturdyStorage.MODID, dist = Dist.CLIENT)
public class CreateSturdyStorageClient {

    public CreateSturdyStorageClient(IEventBus modEventBus, ModContainer modContainer) {
        ModBlocks.VAULTS.forEach(vault -> {
            TypedItemVaultCTBehaviour behaviour = new TypedItemVaultCTBehaviour(vault.getId());
            CreateClient.MODEL_SWAPPER.getCustomBlockModels()
                    .register(vault.getId(), model -> new CTModel(model, behaviour));
        });

        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, VaultUpgradeClientHandler::onClientTick);
    }
}
