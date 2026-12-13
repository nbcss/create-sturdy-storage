package io.github.nbcss.sturdystorage.compat.thresholdswitch;

/**
 * Added to Create's {@code ThresholdSwitchBlockEntity} by a mixin: the storage measure chosen for that switch.
 */
public interface StorageThresholdSwitch {

    StorageThresholdMode createsturdystorage$getStorageMode();

    void createsturdystorage$setStorageMode(StorageThresholdMode mode);

    /** Whether the switch currently faces a typed item storage (works on both sides). */
    boolean createsturdystorage$isStorageTarget();
}
