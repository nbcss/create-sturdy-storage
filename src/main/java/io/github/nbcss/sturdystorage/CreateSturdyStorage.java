package io.github.nbcss.sturdystorage;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllCreativeModeTabs;
import io.github.nbcss.sturdystorage.registry.ModBlockEntityTypes;
import io.github.nbcss.sturdystorage.registry.ModBlocks;
import io.github.nbcss.sturdystorage.registry.ModItems;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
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
