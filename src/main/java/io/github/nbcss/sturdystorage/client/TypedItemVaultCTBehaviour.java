package io.github.nbcss.sturdystorage.client;

import com.simibubi.create.api.connectivity.ConnectivityHandler;
import com.simibubi.create.foundation.block.connected.AllCTTypes;
import com.simibubi.create.foundation.block.connected.CTSpriteShiftEntry;
import com.simibubi.create.foundation.block.connected.CTSpriteShifter;
import com.simibubi.create.foundation.block.connected.ConnectedTextureBehaviour;
import io.github.nbcss.sturdystorage.content.vault.TypedItemVaultBlock;
import net.createmod.catnip.data.Couple;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;


public class TypedItemVaultCTBehaviour extends ConnectedTextureBehaviour.Base {

    private final Couple<CTSpriteShiftEntry> top;
    private final Couple<CTSpriteShiftEntry> front;
    private final Couple<CTSpriteShiftEntry> side;
    private final Couple<CTSpriteShiftEntry> bottom;

    public TypedItemVaultCTBehaviour(ResourceLocation vaultId) {
        top = shifts(vaultId, "top");
        front = shifts(vaultId, "front");
        side = shifts(vaultId, "side");
        bottom = shifts(vaultId, "bottom");
    }

    private static Couple<CTSpriteShiftEntry> shifts(ResourceLocation vaultId, String face) {
        String prefixed = "block/vault/" + vaultId.getPath() + "_" + face;
        return Couple.createWithContext(medium -> CTSpriteShifter.getCT(AllCTTypes.RECTANGLE,
                vaultId.withPath(prefixed + "_small"), vaultId.withPath(prefixed + (medium ? "_medium" : "_large"))));
    }

    @Override
    public @Nullable CTSpriteShiftEntry getShift(BlockState state, Direction direction, @Nullable TextureAtlasSprite sprite) {
        Axis vaultAxis = TypedItemVaultBlock.getVaultBlockAxis(state);
        if (vaultAxis == null) {
            return null;
        }
        boolean small = !TypedItemVaultBlock.isLarge(state);
        if (direction.getAxis() == vaultAxis) {
            return front.get(small);
        }
        if (direction == Direction.UP) {
            return top.get(small);
        }
        if (direction == Direction.DOWN) {
            return bottom.get(small);
        }
        return side.get(small);
    }

    @Override
    protected Direction getUpDirection(BlockAndTintGetter reader, BlockPos pos, BlockState state, Direction face) {
        Axis vaultAxis = TypedItemVaultBlock.getVaultBlockAxis(state);
        if (vaultAxis == Axis.Y) {
            // Vertical vault
            return super.getUpDirection(reader, pos, state, face);
        }
        boolean alongX = vaultAxis == Axis.X;
        if (face.getAxis().isVertical() && alongX) {
            return super.getUpDirection(reader, pos, state, face).getClockWise();
        }
        if (face.getAxis() == vaultAxis || face.getAxis().isVertical()) {
            return super.getUpDirection(reader, pos, state, face);
        }
        return Direction.fromAxisAndDirection(vaultAxis, alongX ? AxisDirection.POSITIVE : AxisDirection.NEGATIVE);
    }

    @Override
    protected Direction getRightDirection(BlockAndTintGetter reader, BlockPos pos, BlockState state, Direction face) {
        Axis vaultAxis = TypedItemVaultBlock.getVaultBlockAxis(state);
        if (vaultAxis == Axis.Y) {
            // Vertical vault
            return super.getRightDirection(reader, pos, state, face);
        }
        if (face.getAxis().isVertical() && vaultAxis == Axis.X) {
            return super.getRightDirection(reader, pos, state, face).getClockWise();
        }
        if (face.getAxis() == vaultAxis || face.getAxis().isVertical()) {
            return super.getRightDirection(reader, pos, state, face);
        }
        return Direction.fromAxisAndDirection(Axis.Y, face.getAxisDirection());
    }

    @Override
    public boolean connectsTo(BlockState state, BlockState other, BlockAndTintGetter reader, BlockPos pos,
                              BlockPos otherPos, Direction face) {
        return state == other && ConnectivityHandler.isConnected(reader, pos, otherPos);
    }
}
