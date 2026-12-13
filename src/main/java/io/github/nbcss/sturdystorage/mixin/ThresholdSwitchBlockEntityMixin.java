package io.github.nbcss.sturdystorage.mixin;

import com.simibubi.create.content.redstone.thresholdSwitch.ThresholdSwitchBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import io.github.nbcss.sturdystorage.compat.thresholdswitch.VaultThresholdMode;
import io.github.nbcss.sturdystorage.compat.thresholdswitch.VaultThresholdSwitch;
import io.github.nbcss.sturdystorage.content.vault.SturdyVaultBlock;
import io.github.nbcss.sturdystorage.content.vault.SturdyVaultBlockEntity;
import io.github.nbcss.sturdystorage.content.vault.storage.SturdyStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;


@Mixin(value = ThresholdSwitchBlockEntity.class, remap = false)
abstract class ThresholdSwitchBlockEntityMixin implements VaultThresholdSwitch {

    @Unique
    private static final String createsturdystorage$TAG_MODE = "createsturdystorage:VaultMeasure";

    @Shadow
    public int currentMinLevel;
    @Shadow
    public int currentLevel;
    @Shadow
    public int currentMaxLevel;
    @Shadow
    private FilteringBehaviour filtering;

    @Unique
    private VaultThresholdMode createsturdystorage$vaultMode = VaultThresholdMode.DEFAULT;

    @Shadow
    private BlockPos getTargetPos() {
        throw new AssertionError();
    }

    @Override
    public VaultThresholdMode createsturdystorage$getVaultMode() {
        return createsturdystorage$vaultMode;
    }

    @Override
    public void createsturdystorage$setVaultMode(VaultThresholdMode mode) {
        createsturdystorage$vaultMode = mode;
    }

    @Override
    public boolean createsturdystorage$isVaultTarget() {
        Level level = ((BlockEntity) (Object) this).getLevel();
        return level != null && SturdyVaultBlock.isVault(level.getBlockState(getTargetPos()));
    }

    /**
     * Wraps the clamp itself: its arguments are already loaded when an injection before the call would run, so the
     * vault values must be passed in here rather than only written to the fields.
     */
    @WrapOperation(method = "updateCurrentLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/Mth;clamp(III)I"))
    private int createsturdystorage$measureVault(int value, int min, int max, Operation<Integer> original) {
        Level level = ((BlockEntity) (Object) this).getLevel();
        if (level != null && level.getBlockEntity(getTargetPos()) instanceof SturdyVaultBlockEntity vault) {
            SturdyStorage storage = vault.getStructureStorage();
            if (storage != null) {
                VaultThresholdMode.Levels levels = createsturdystorage$vaultMode
                        .measure(storage, filtering::test, filtering.getFilter().isEmpty());
                currentMinLevel = 0;
                currentMaxLevel = levels.max();
                return original.call(levels.current(), 0, levels.max());
            }
        }
        return original.call(value, min, max);
    }

    @Inject(method = "format", at = @At("HEAD"), cancellable = true)
    private void createsturdystorage$formatVaultMeasure(int value, boolean stacks,
                                                        CallbackInfoReturnable<MutableComponent> cir) {
        if (createsturdystorage$isVaultTarget()) {
            cir.setReturnValue(createsturdystorage$vaultMode.format(value));
        }
    }

    @Inject(method = "read", at = @At("HEAD"))
    private void createsturdystorage$readMode(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket,
                                              CallbackInfo ci) {
        createsturdystorage$vaultMode = tag.contains(createsturdystorage$TAG_MODE, Tag.TAG_STRING)
                ? VaultThresholdMode.byName(tag.getString(createsturdystorage$TAG_MODE))
                : VaultThresholdMode.DEFAULT;
    }

    /** {@code writeCommon} feeds both the normal save and the schematic-safe copy. */
    @Inject(method = "writeCommon", at = @At("TAIL"))
    private void createsturdystorage$writeMode(CompoundTag tag, CallbackInfo ci) {
        tag.putString(createsturdystorage$TAG_MODE, createsturdystorage$vaultMode.getSerializedName());
    }
}
