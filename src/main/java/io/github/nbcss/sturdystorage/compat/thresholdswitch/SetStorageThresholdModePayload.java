package io.github.nbcss.sturdystorage.compat.thresholdswitch;

import com.simibubi.create.content.redstone.thresholdSwitch.ThresholdSwitchBlockEntity;
import io.github.nbcss.sturdystorage.CreateSturdyStorage;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;


public record SetStorageThresholdModePayload(BlockPos pos, StorageThresholdMode mode) implements CustomPacketPayload {

    public static final Type<SetStorageThresholdModePayload> TYPE =
            new Type<>(CreateSturdyStorage.id("set_storage_threshold_mode"));

    public static final StreamCodec<ByteBuf, SetStorageThresholdModePayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, SetStorageThresholdModePayload::pos,
            StorageThresholdMode.STREAM_CODEC, SetStorageThresholdModePayload::mode,
            SetStorageThresholdModePayload::new);

    private static final double MAX_DISTANCE = 20;

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SetStorageThresholdModePayload payload, IPayloadContext context) {
        Player player = context.player();
        Level level = player.level();
        BlockPos pos = payload.pos();
        if (!level.isLoaded(pos) || !player.position().closerThan(Vec3.atCenterOf(pos), MAX_DISTANCE)) {
            return;
        }
        if (level.getBlockEntity(pos) instanceof ThresholdSwitchBlockEntity thresholdSwitch
                && thresholdSwitch instanceof StorageThresholdSwitch storageSwitch) {
            storageSwitch.createsturdystorage$setStorageMode(payload.mode());
            thresholdSwitch.updateCurrentLevel();
            thresholdSwitch.notifyUpdate();
        }
    }
}
