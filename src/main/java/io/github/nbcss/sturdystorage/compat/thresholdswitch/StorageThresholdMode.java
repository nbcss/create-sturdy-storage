package io.github.nbcss.sturdystorage.compat.thresholdswitch;

import io.github.nbcss.sturdystorage.api.TypedItemStorage;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

/**
 * What a threshold switch measures when monitoring a {@link io.github.nbcss.sturdystorage.api.TypedItemStorage}.
 */
public enum StorageThresholdMode {
    /** Stored types, out of the type limit. */
    TYPE("type"),
    /** Units of weight, out of the unit limit. */
    UNIT("unit"),
    /** Same values as {@link #UNIT}; the screen shows and steps them in stacks of 64 units, like Create's Stacks. */
    STACK_UNIT("stack_unit"),
    /** The fuller of the type and unit fill levels, as 0–100. */
    CAPACITY_PERCENTAGE("capacity_percentage");

    public static final StorageThresholdMode DEFAULT = UNIT;
    public static final StreamCodec<ByteBuf, StorageThresholdMode> STREAM_CODEC =
            ByteBufCodecs.VAR_INT.map(StorageThresholdMode::byId, StorageThresholdMode::ordinal);

    private static final String LANG_PREFIX = "createsturdystorage.threshold_switch.";

    private final String name;

    StorageThresholdMode(String name) {
        this.name = name;
    }

    public String getSerializedName() {
        return name;
    }

    public static StorageThresholdMode byId(int id) {
        StorageThresholdMode[] values = values();
        return id >= 0 && id < values.length ? values[id] : DEFAULT;
    }

    public static StorageThresholdMode byName(String name) {
        for (StorageThresholdMode mode : values()) {
            if (mode.name.equals(name)) {
                return mode;
            }
        }
        return DEFAULT;
    }

    /** Option names for the switch screen's selector, in ordinal order. */
    public static List<Component> optionNames() {
        return Arrays.stream(values())
                .<Component>map(mode -> Component.translatable(LANG_PREFIX + "mode." + mode.name))
                .toList();
    }

    public static MutableComponent selectorTitle() {
        return Component.translatable(LANG_PREFIX + "measure");
    }

    /** Short label next to the threshold inputs. */
    public MutableComponent suffix() {
        return Component.translatable(LANG_PREFIX + "suffix." + name);
    }

    /** A value with its unit, for the screen's tooltips. */
    public MutableComponent format(int value) {
        return Component.literal(value + (this == CAPACITY_PERCENTAGE ? "" : " ")).append(suffix());
    }

    /** The switch's current level and maximum for a typed item storage, counting only types that pass the filter. */
    public Levels measure(TypedItemStorage storage, Predicate<ItemStack> filter, boolean filterIsEmpty) {
        long types;
        long units;
        if (filterIsEmpty) {
            types = storage.typeCount();
            units = storage.usedUnits();
        } else {
            long[] counted = new long[2];
            storage.forEachType((stack, stackUnits) -> {
                if (filter.test(stack)) {
                    counted[0]++;
                    counted[1] += stackUnits;
                }
            });
            types = counted[0];
            units = counted[1];
        }
        return switch (this) {
            case TYPE -> new Levels(clamp(types), clamp(storage.typeCapacity()));
            case UNIT, STACK_UNIT -> new Levels(clamp(units), clamp(storage.unitCapacity()));
            case CAPACITY_PERCENTAGE -> new Levels((int) Math.floor(storage.fillFraction(types, units) * 100), 100);
        };
    }

    private static int clamp(long value) {
        return Math.clamp(value, 0, Integer.MAX_VALUE);
    }

    public record Levels(int current, int max) {
    }
}
