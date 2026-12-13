package io.github.nbcss.sturdystorage.client;

import com.simibubi.create.foundation.gui.widget.SelectionScrollInput;
import io.github.nbcss.sturdystorage.compat.thresholdswitch.StorageThresholdMode;


public class StorageModeScrollInput extends SelectionScrollInput {

    public StorageModeScrollInput(int x, int y, int width, int height) {
        super(x, y, width, height);
    }

    public StorageThresholdMode getMode() {
        return StorageThresholdMode.byId(state);
    }

    @Override
    public int getState() {
        return getMode() == StorageThresholdMode.STACK_UNIT ? 1 : 0;
    }
}
