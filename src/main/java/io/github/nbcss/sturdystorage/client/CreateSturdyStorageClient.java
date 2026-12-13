package io.github.nbcss.sturdystorage.client;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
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

import java.util.Map;

@Mod(value = CreateSturdyStorage.MODID, dist = Dist.CLIENT)
public class CreateSturdyStorageClient {

    //TODO placeholder tints over Create's vault textures, until each tier has its own textures
    private static final Map<String, Integer> PLACEHOLDER_TINTS = Map.of(
            "reinforced_vault", 0xFFB8BEC4,
            "shiny_vault", 0xFFFFE680,
            "brass_vault", 0xFFE8B070,
            "sturdy_vault", 0xFF9A8F88);

    public CreateSturdyStorageClient(IEventBus modEventBus, ModContainer modContainer) {
        ModBlocks.VAULTS.forEach(vault -> CreateClient.MODEL_SWAPPER.getCustomBlockModels()
                .register(vault.getId(), model -> new CTModel(model, new TypedItemVaultCTBehaviour())));

        modEventBus.addListener(CreateSturdyStorageClient::registerBlockColors);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, VaultUpgradeClientHandler::onClientTick);
        modEventBus.addListener(CreateSturdyStorageClient::registerItemColors);
    }

    private static int tint(String name) {
        return PLACEHOLDER_TINTS.getOrDefault(name, 0xFFFFFFFF);
    }

    private static void registerBlockColors(RegisterColorHandlersEvent.Block event) {
        ModBlocks.VAULTS.forEach(vault -> {
            int tint = tint(vault.getId().getPath());
            event.register((state, level, pos, tintIndex) -> tint, vault.get());
        });
    }

    private static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        ModItems.VAULTS.forEach(vault -> {
            int tint = tint(vault.getId().getPath());
            event.register((stack, tintIndex) -> tint, vault.get());
        });
    }
}
