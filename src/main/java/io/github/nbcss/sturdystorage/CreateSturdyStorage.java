package io.github.nbcss.sturdystorage;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllCreativeModeTabs;
import com.simibubi.create.api.connectivity.ConnectivityHandler;
import com.simibubi.create.api.contraption.BlockMovementChecks;
import com.simibubi.create.api.packager.InventoryIdentifier;
import com.simibubi.create.api.packager.unpacking.UnpackingHandler;
import io.github.nbcss.sturdystorage.compat.thresholdswitch.SetVaultThresholdModePayload;
import io.github.nbcss.sturdystorage.content.vault.SturdyVaultBlock;
import io.github.nbcss.sturdystorage.content.vault.SturdyVaultBlockEntity;
import io.github.nbcss.sturdystorage.content.vault.SturdyVaultUnpackingHandler;
import io.github.nbcss.sturdystorage.content.vault.VaultCapacity;
import io.github.nbcss.sturdystorage.registry.ModBlockEntityTypes;
import io.github.nbcss.sturdystorage.registry.ModBlocks;
import io.github.nbcss.sturdystorage.registry.ModItems;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.Logger;

@Mod(CreateSturdyStorage.MODID)
public class CreateSturdyStorage {

    public static final String MODID = "createsturdystorage";
    public static final Logger LOGGER = LogUtils.getLogger();

    public CreateSturdyStorage(IEventBus modEventBus, ModContainer modContainer) {
        ModBlocks.REGISTER.register(modEventBus);
        ModItems.REGISTER.register(modEventBus);
        ModBlockEntityTypes.REGISTER.register(modEventBus);

        modEventBus.addListener(CreateSturdyStorage::addCreativeTabContents);
        modEventBus.addListener(CreateSturdyStorage::registerCapabilities);
        modEventBus.addListener(CreateSturdyStorage::commonSetup);
        modEventBus.addListener(RegisterDataMapTypesEvent.class, event -> event.register(VaultCapacity.DATA_MAP));
        modEventBus.addListener(RegisterPayloadHandlersEvent.class, event -> event.registrar("1")
                .playToServer(SetVaultThresholdModePayload.TYPE, SetVaultThresholdModePayload.STREAM_CODEC,
                        SetVaultThresholdModePayload::handle));
        NeoForge.EVENT_BUS.addListener(VaultCapacity::onDataMapsUpdated);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntityTypes.STURDY_VAULT.get(),
                (vault, side) -> vault.getItemHandler());
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            UnpackingHandler.REGISTRY.register(ModBlocks.STURDY_VAULT.get(), SturdyVaultUnpackingHandler.INSTANCE);
            InventoryIdentifier.REGISTRY.register(ModBlocks.STURDY_VAULT.get(), (level, state, face) ->
                    level.getBlockEntity(face.getPos()) instanceof SturdyVaultBlockEntity vault
                            ? vault.getInventoryIdentifier()
                            : null);
            BlockMovementChecks.registerAttachedCheck((state, level, pos, direction) -> SturdyVaultBlock.isVault(state)
                    ? BlockMovementChecks.CheckResult.of(ConnectivityHandler.isConnected(level, pos, pos.relative(direction)))
                    : BlockMovementChecks.CheckResult.PASS);
        });
    }

    private static void addCreativeTabContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == AllCreativeModeTabs.BASE_CREATIVE_TAB.getKey()) {
            event.accept(ModItems.STURDY_VAULT);
        }
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
