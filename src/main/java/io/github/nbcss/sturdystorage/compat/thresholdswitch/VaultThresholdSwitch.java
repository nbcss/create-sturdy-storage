package io.github.nbcss.sturdystorage.compat.thresholdswitch;

/**
 * Added to Create's {@code ThresholdSwitchBlockEntity} by a mixin: the vault measure chosen for that switch.
 */
public interface VaultThresholdSwitch {

    VaultThresholdMode createsturdystorage$getVaultMode();

    void createsturdystorage$setVaultMode(VaultThresholdMode mode);

    /** Whether the switch currently faces a Sturdy Vault (works on both sides). */
    boolean createsturdystorage$isVaultTarget();
}
