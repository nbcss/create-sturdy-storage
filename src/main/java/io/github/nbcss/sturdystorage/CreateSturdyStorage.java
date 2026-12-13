package io.github.nbcss.sturdystorage;

import io.github.nbcss.sturdystorage.content.vault.upgrade.VaultUpgradeEvents;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllCreativeModeTabs;
import com.simibubi.create.api.connectivity.ConnectivityHandler;
import com.simibubi.create.api.contraption.BlockMovementChecks;
import com.simibubi.create.api.packager.InventoryIdentifier;
import com.simibubi.create.api.packager.unpacking.UnpackingHandler;
import io.github.nbcss.sturdystorage.compat.thresholdswitch.SetStorageThresholdModePayload;
import io.github.nbcss.sturdystorage.content.vault.TypedItemVaultBlock;
import io.github.nbcss.sturdystorage.content.vault.TypedItemVaultBlockEntity;
import io.github.nbcss.sturdystorage.compat.packager.TypedItemStorageUnpackingHandler;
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
                .playToServer(SetStorageThresholdModePayload.TYPE, SetStorageThresholdModePayload.STREAM_CODEC,
                        SetStorageThresholdModePayload::handle));
        NeoForge.EVENT_BUS.addListener(VaultCapacity::onDataMapsUpdated);
        NeoForge.EVENT_BUS.addListener(VaultUpgradeEvents::onRightClickBlock);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        ModBlockEntityTypes.VAULTS.values().forEach(type -> event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK, type.get(), (vault, side) -> vault.getItemHandler()));
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            for (var vault : ModBlocks.VAULTS) {
                UnpackingHandler.REGISTRY.register(vault.get(), TypedItemStorageUnpackingHandler.INSTANCE);
                InventoryIdentifier.REGISTRY.register(vault.get(), (level, state, face) ->
                        level.getBlockEntity(face.getPos()) instanceof TypedItemVaultBlockEntity be
                                ? be.getInventoryIdentifier()
                                : null);
            }
            BlockMovementChecks.registerAttachedCheck((state, level, pos, direction) -> TypedItemVaultBlock.isVault(state)
                    ? BlockMovementChecks.CheckResult.of(ConnectivityHandler.isConnected(level, pos, pos.relative(direction)))
                    : BlockMovementChecks.CheckResult.PASS);
        });
    }

    private static void addCreativeTabContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == AllCreativeModeTabs.BASE_CREATIVE_TAB.getKey()) {
            ModItems.VAULTS.forEach(event::accept);
            ModItems.VAULT_UPGRADES.forEach(event::accept);
        }
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
