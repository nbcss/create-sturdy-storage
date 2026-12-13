package io.github.nbcss.sturdystorage.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.redstone.thresholdSwitch.ThresholdSwitchBlockEntity;
import com.simibubi.create.content.redstone.thresholdSwitch.ThresholdSwitchScreen;
import com.simibubi.create.foundation.gui.widget.SelectionScrollInput;
import io.github.nbcss.sturdystorage.client.VaultModeScrollInput;
import io.github.nbcss.sturdystorage.compat.thresholdswitch.SetVaultThresholdModePayload;
import io.github.nbcss.sturdystorage.compat.thresholdswitch.VaultThresholdMode;
import io.github.nbcss.sturdystorage.compat.thresholdswitch.VaultThresholdSwitch;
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
    private void createsturdystorage$useVaultSelector(CallbackInfo ci) {
        if (!(blockEntity instanceof VaultThresholdSwitch vaultSwitch) || !vaultSwitch.createsturdystorage$isVaultTarget()) {
            return;
        }
        VaultModeScrollInput selector = new VaultModeScrollInput(
                inStacks.getX(), inStacks.getY(), inStacks.getWidth(), inStacks.getHeight());
        selector.forOptions(VaultThresholdMode.optionNames())
                .titled(VaultThresholdMode.selectorTitle())
                .setState(vaultSwitch.createsturdystorage$getVaultMode().ordinal());
        // Applied at once, so the server recomputes the range while the screen is still open.
        selector.calling(state -> {
            VaultThresholdMode mode = VaultThresholdMode.byId(state);
            vaultSwitch.createsturdystorage$setVaultMode(mode);
            PacketDistributor.sendToServer(new SetVaultThresholdModePayload(blockEntity.getBlockPos(), mode));
        });
        inStacks = selector;
    }

    /** The unit label next to both threshold inputs: Create asks for "Items" or "Stacks" there. */
    @WrapOperation(method = "renderWindow", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/foundation/utility/CreateLang;translateDirect(Ljava/lang/String;[Ljava/lang/Object;)Lnet/minecraft/network/chat/MutableComponent;"))
    private MutableComponent createsturdystorage$vaultSuffix(String key, Object[] args, Operation<MutableComponent> original) {
        if (inStacks instanceof VaultModeScrollInput selector
                && ("schedule.condition.threshold.items".equals(key) || "schedule.condition.threshold.stacks".equals(key))) {
            return selector.getMode().suffix();
        }
        return original.call(key, args);
    }
}
