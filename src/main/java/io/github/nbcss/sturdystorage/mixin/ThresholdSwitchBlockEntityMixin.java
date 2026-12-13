package io.github.nbcss.sturdystorage.mixin;

import io.github.nbcss.sturdystorage.api.TypedItemStorage;
import com.simibubi.create.content.redstone.thresholdSwitch.ThresholdSwitchBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import io.github.nbcss.sturdystorage.compat.thresholdswitch.StorageThresholdMode;
import io.github.nbcss.sturdystorage.compat.thresholdswitch.StorageThresholdSwitch;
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
abstract class ThresholdSwitchBlockEntityMixin implements StorageThresholdSwitch {

    @Unique
    private static final String createsturdystorage$TAG_MODE = "createsturdystorage:StorageMeasure";

    @Shadow
    public int currentMinLevel;
    @Shadow
    public int currentLevel;
    @Shadow
    public int currentMaxLevel;
    @Shadow
    private FilteringBehaviour filtering;

    @Unique
    private StorageThresholdMode createsturdystorage$storageMode = StorageThresholdMode.DEFAULT;

    @Shadow
    private BlockPos getTargetPos() {
        throw new AssertionError();
    }

    @Override
    public StorageThresholdMode createsturdystorage$getStorageMode() {
        return createsturdystorage$storageMode;
    }

    @Override
    public void createsturdystorage$setStorageMode(StorageThresholdMode mode) {
        createsturdystorage$storageMode = mode;
    }

    @Override
    public boolean createsturdystorage$isStorageTarget() {
        Level level = ((BlockEntity) (Object) this).getLevel();
        return level != null && TypedItemStorage.isProvidedAt(level, getTargetPos());
    }

    /**
     * Wraps the clamp itself: its arguments are already loaded when an injection before the call would run, so the
     * storage values must be passed in here rather than only written to the fields.
     */
    @WrapOperation(method = "updateCurrentLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/Mth;clamp(III)I"))
    private int createsturdystorage$measureStorage(int value, int min, int max, Operation<Integer> original) {
        Level level = ((BlockEntity) (Object) this).getLevel();
        TypedItemStorage storage = level == null ? null : TypedItemStorage.at(level, getTargetPos());
        if (storage != null) {
            StorageThresholdMode.Levels levels = createsturdystorage$storageMode
                    .measure(storage, filtering::test, filtering.getFilter().isEmpty());
            currentMinLevel = 0;
            currentMaxLevel = levels.max();
            return original.call(levels.current(), 0, levels.max());
        }
        return original.call(value, min, max);
    }

    @Inject(method = "format", at = @At("HEAD"), cancellable = true)
    private void createsturdystorage$formatStorageMeasure(int value, boolean stacks,
                                                        CallbackInfoReturnable<MutableComponent> cir) {
        if (createsturdystorage$isStorageTarget()) {
            cir.setReturnValue(createsturdystorage$storageMode.format(value));
        }
    }

    @Inject(method = "read", at = @At("HEAD"))
    private void createsturdystorage$readMode(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket,
                                              CallbackInfo ci) {
        createsturdystorage$storageMode = tag.contains(createsturdystorage$TAG_MODE, Tag.TAG_STRING)
                ? StorageThresholdMode.byName(tag.getString(createsturdystorage$TAG_MODE))
                : StorageThresholdMode.DEFAULT;
    }

    /** {@code writeCommon} feeds both the normal save and the schematic-safe copy. */
    @Inject(method = "writeCommon", at = @At("TAIL"))
    private void createsturdystorage$writeMode(CompoundTag tag, CallbackInfo ci) {
        tag.putString(createsturdystorage$TAG_MODE, createsturdystorage$storageMode.getSerializedName());
    }
}
