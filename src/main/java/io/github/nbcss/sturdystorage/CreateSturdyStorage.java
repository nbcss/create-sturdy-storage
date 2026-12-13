package io.github.nbcss.sturdystorage;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(CreateSturdyStorage.MODID)
public class CreateSturdyStorage {

    public static final String MODID = "createsturdystorage";
    public static final Logger LOGGER = LogUtils.getLogger();

    public CreateSturdyStorage(IEventBus modEventBus, ModContainer modContainer) {

    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
