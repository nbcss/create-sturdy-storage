package io.github.nbcss.sturdystorage.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.redstone.thresholdSwitch.ThresholdSwitchBlockEntity;
import com.simibubi.create.content.redstone.thresholdSwitch.ThresholdSwitchScreen;
import com.simibubi.create.foundation.gui.widget.SelectionScrollInput;
import io.github.nbcss.sturdystorage.client.StorageModeScrollInput;
import io.github.nbcss.sturdystorage.compat.thresholdswitch.SetStorageThresholdModePayload;
import io.github.nbcss.sturdystorage.compat.thresholdswitch.StorageThresholdMode;
import io.github.nbcss.sturdystorage.compat.thresholdswitch.StorageThresholdSwitch;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;


@Mixin(value = ThresholdSwitchScreen.class, remap = false)
abstract class ThresholdSwitchScreenMixin {

    @Shadow
    private SelectionScrollInput inStacks;
    @Shadow
    private ThresholdSwitchBlockEntity blockEntity;

    @Inject(method = "init", at = @At(value = "FIELD", opcode = org.objectweb.asm.Opcodes.PUTFIELD,
            target = "Lcom/simibubi/create/content/redstone/thresholdSwitch/ThresholdSwitchScreen;inStacks:Lcom/simibubi/create/foundation/gui/widget/SelectionScrollInput;",
            shift = At.Shift.AFTER))
    private void createsturdystorage$useStorageSelector(CallbackInfo ci) {
        if (!(blockEntity instanceof StorageThresholdSwitch storageSwitch) || !storageSwitch.createsturdystorage$isStorageTarget()) {
            return;
        }
        StorageModeScrollInput selector = new StorageModeScrollInput(
                inStacks.getX(), inStacks.getY(), inStacks.getWidth(), inStacks.getHeight());
        selector.forOptions(StorageThresholdMode.optionNames())
                .titled(StorageThresholdMode.selectorTitle())
                .setState(storageSwitch.createsturdystorage$getStorageMode().ordinal());
        // Applied at once, so the server recomputes the range while the screen is still open.
        selector.calling(state -> {
            StorageThresholdMode mode = StorageThresholdMode.byId(state);
            storageSwitch.createsturdystorage$setStorageMode(mode);
            PacketDistributor.sendToServer(new SetStorageThresholdModePayload(blockEntity.getBlockPos(), mode));
        });
        inStacks = selector;
    }

    /** The unit label next to both threshold inputs: Create asks for "Items" or "Stacks" there. */
    @WrapOperation(method = "renderWindow", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/foundation/utility/CreateLang;translateDirect(Ljava/lang/String;[Ljava/lang/Object;)Lnet/minecraft/network/chat/MutableComponent;"))
    private MutableComponent createsturdystorage$storageSuffix(String key, Object[] args, Operation<MutableComponent> original) {
        if (inStacks instanceof StorageModeScrollInput selector
                && ("schedule.condition.threshold.items".equals(key) || "schedule.condition.threshold.stacks".equals(key))) {
            return selector.getMode().suffix();
        }
        return original.call(key, args);
    }
}
