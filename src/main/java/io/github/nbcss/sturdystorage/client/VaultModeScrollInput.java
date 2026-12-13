package io.github.nbcss.sturdystorage.client;

import com.simibubi.create.foundation.gui.widget.SelectionScrollInput;
import io.github.nbcss.sturdystorage.compat.thresholdswitch.VaultThresholdMode;


public class VaultModeScrollInput extends SelectionScrollInput {

    public VaultModeScrollInput(int x, int y, int width, int height) {
        super(x, y, width, height);
    }

    public VaultThresholdMode getMode() {
        return VaultThresholdMode.byId(state);
    }

    @Override
    public int getState() {
        return getMode() == VaultThresholdMode.STACK_UNIT ? 1 : 0;
    }
}
