package io.github.nbcss.sturdystorage.client;

import com.simibubi.create.CreateClient;
import com.simibubi.create.foundation.block.connected.CTModel;
import io.github.nbcss.sturdystorage.CreateSturdyStorage;
import io.github.nbcss.sturdystorage.registry.ModBlocks;
import io.github.nbcss.sturdystorage.registry.ModItems;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

@Mod(value = CreateSturdyStorage.MODID, dist = Dist.CLIENT)
public class CreateSturdyStorageClient {

    //TODO
    private static final int PLACEHOLDER_TINT = 0xFF9A8F88;

    public CreateSturdyStorageClient(IEventBus modEventBus, ModContainer modContainer) {
        CreateClient.MODEL_SWAPPER.getCustomBlockModels().register(ModBlocks.STURDY_VAULT.getId(),
                model -> new CTModel(model, new SturdyVaultCTBehaviour()));

        modEventBus.addListener(CreateSturdyStorageClient::registerBlockColors);
        modEventBus.addListener(CreateSturdyStorageClient::registerItemColors);
    }

    private static void registerBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tintIndex) -> PLACEHOLDER_TINT, ModBlocks.STURDY_VAULT.get());
    }

    private static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tintIndex) -> PLACEHOLDER_TINT, ModItems.STURDY_VAULT.get());
    }
}
