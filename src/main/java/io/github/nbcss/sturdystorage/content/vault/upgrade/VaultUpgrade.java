package io.github.nbcss.sturdystorage.content.vault.upgrade;

import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.kinetics.deployer.ItemApplicationRecipe;
import com.simibubi.create.content.logistics.vault.ItemVaultBlockEntity;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.foundation.blockEntity.IMultiBlockEntityContainer;
import io.github.nbcss.sturdystorage.api.TypedItemStorage;
import io.github.nbcss.sturdystorage.content.vault.TypedItemVaultBlock;
import io.github.nbcss.sturdystorage.content.vault.TypedItemVaultBlockEntity;
import io.github.nbcss.sturdystorage.content.vault.VaultCapacity;
import io.github.nbcss.sturdystorage.content.vault.storage.TypedItemVault;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Upgrading a placed vault structure in place with a Vault Upgrade item.
 */
public final class VaultUpgrade {

    private VaultUpgrade() {
    }

    public enum Status {
        CAN_UPGRADE("can_upgrade", ChatFormatting.GREEN),
        NOT_ENOUGH_ITEMS("not_enough_items", ChatFormatting.RED),
        TOO_MANY_ITEMS("too_many_items", ChatFormatting.RED);

        private final String key;
        private final ChatFormatting color;

        Status(String key, ChatFormatting color) {
            this.key = key;
            this.color = color;
        }

        public Component message() {
            return Component.translatable("createsturdystorage.vault_upgrade." + key).withStyle(color);
        }
    }

    /**
     * An upgrade that applies to the structure being looked at.
     *
     * @param cost     upgrade items to pay: one per block, 0 in creative
     * @param fits     whether the contents fit the upgraded structure (a prediction on the client)
     * @param contents server only: copies of everything stored, to move into the upgraded structure
     */
    public record Plan(Item upgradeItem, TypedItemVaultBlock target, BlockPos controllerPos, int width, int length,
                       Axis axis, List<BlockPos> parts, int cost, boolean fits, @Nullable List<ItemStack> contents) {

        public Status status(Player player) {
            if (!fits) {
                return Status.TOO_MANY_ITEMS;
            }
            return cost > 0 && countItems(player, upgradeItem) < cost ? Status.NOT_ENOUGH_ITEMS : Status.CAN_UPGRADE;
        }

        public AABB bounds() {
            return AABB.encapsulatingFullBlocks(parts.getFirst(), parts.getLast());
        }
    }

    private record Target(TypedItemVaultBlock block, boolean consumesUpgrade) {
    }

    // ---- analysis ----

    /** The upgrade {@code held} would perform on the structure at {@code pos}, or null if it doesn't apply. */
    @Nullable
    public static Plan analyse(Level level, BlockPos pos, ItemStack held, Player player) {
        if (held.isEmpty()) {
            return null;
        }
        BlockState state = level.getBlockState(pos);
        if (!(level.getBlockEntity(pos) instanceof IMultiBlockEntityContainer.Inventory part)) {
            return null;
        }
        Target target = findTarget(level, state.getBlock(), held);
        if (target == null) {
            return null;
        }
        BlockPos controllerPos = part.getController();
        if (controllerPos == null
                || !(level.getBlockEntity(controllerPos) instanceof IMultiBlockEntityContainer.Inventory controller)) {
            return null;
        }
        int width = controller.getWidth();
        int length = controller.getHeight();
        Axis axis = controller.getMainConnectionAxis();
        List<BlockPos> parts = partPositions(controllerPos, width, length, axis);
        for (BlockPos partPos : parts) {
            if (!level.isLoaded(partPos) || !level.getBlockState(partPos).is(state.getBlock())) {
                return null; // a broken or partly unloaded structure: not upgradable
            }
        }

        VaultCapacity perBlock = VaultCapacity.of(target.block().defaultBlockState());
        long typeLimit = (long) parts.size() * perBlock.types();
        long unitLimit = (long) parts.size() * perBlock.units();
        List<ItemStack> contents = null;
        boolean fits;
        if (level.isClientSide()) {
            fits = !(controller instanceof TypedItemVaultBlockEntity vault)
                    || (vault.getSyncedTypeCount() <= typeLimit && vault.getSyncedUsedUnits() <= unitLimit);
        } else {
            contents = snapshot(level, (BlockEntity) controller, parts);
            if (contents == null) {
                return null;
            }
            fits = fits(contents, typeLimit, unitLimit);
        }
        int cost = target.consumesUpgrade() && !player.isCreative() ? parts.size() : 0;
        return new Plan(held.getItem(), target.block(), controllerPos, width, length, axis, parts, cost, fits, contents);
    }

    /** The vault {@code source} becomes when {@code held} is deployed onto its item, if that is a typed item vault. */
    @Nullable
    private static Target findTarget(Level level, Block source, ItemStack held) {
        ItemStack sourceItem = new ItemStack(source.asItem());
        if (sourceItem.isEmpty()) {
            return null;
        }
        RecipeType<ItemApplicationRecipe> type = AllRecipeTypes.DEPLOYING.getType();
        for (RecipeHolder<ItemApplicationRecipe> holder : level.getRecipeManager().getAllRecipesFor(type)) {
            ItemApplicationRecipe recipe = holder.value();
            if (!recipe.getProcessedItem().test(sourceItem) || !recipe.getRequiredHeldItem().test(held)) {
                continue;
            }
            List<ProcessingOutput> results = recipe.getRollableResults();
            if (results.size() != 1) {
                continue;
            }
            ProcessingOutput result = results.getFirst();
            if (result.getChance() < 1 || result.getStack().getCount() != 1) {
                continue;
            }
            if (result.getStack().getItem() instanceof BlockItem blockItem
                    && blockItem.getBlock() instanceof TypedItemVaultBlock vault && vault != source) {
                return new Target(vault, !recipe.shouldKeepHeldItem());
            }
        }
        return null;
    }

    /** Same layout as {@link TypedItemVaultBlockEntity#getPartPositions()} and Create's item vault. */
    private static List<BlockPos> partPositions(BlockPos controller, int width, int length, Axis axis) {
        List<BlockPos> positions = new ArrayList<>(width * width * length);
        for (int l = 0; l < length; l++) {
            for (int a = 0; a < width; a++) {
                for (int b = 0; b < width; b++) {
                    positions.add(switch (axis) {
                        case X -> controller.offset(l, a, b);
                        case Y -> controller.offset(a, l, b);
                        case Z -> controller.offset(a, b, l);
                    });
                }
            }
        }
        return positions;
    }

    /** Copies of everything the structure stores, or null if its contents can't be read right now. */
    @Nullable
    private static List<ItemStack> snapshot(Level level, BlockEntity controller, List<BlockPos> parts) {
        List<ItemStack> contents = new ArrayList<>();
        if (controller instanceof TypedItemStorage.Provider provider) {
            TypedItemStorage storage = provider.getTypedItemStorage();
            if (storage == null) {
                return null;
            }
            storage.forEachType((stack, units) -> contents.add(stack.copy()));
            return contents;
        }
        if (controller instanceof ItemVaultBlockEntity) {
            // Create's vault keeps a separate inventory in every block; its capability would repeat the whole structure.
            for (BlockPos partPos : parts) {
                if (!(level.getBlockEntity(partPos) instanceof ItemVaultBlockEntity vaultPart)) {
                    return null;
                }
                copyAll(vaultPart.getInventoryOfBlock(), contents);
            }
            return contents;
        }
        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, controller.getBlockPos(), null);
        if (handler == null) {
            return null;
        }
        copyAll(handler, contents);
        return contents;
    }

    private static void copyAll(IItemHandler handler, List<ItemStack> into) {
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                into.add(stack.copy());
            }
        }
    }

    private static boolean fits(List<ItemStack> contents, long typeLimit, long unitLimit) {
        List<ItemStack> types = new ArrayList<>();
        long units = 0;
        for (ItemStack stack : contents) {
            units += (long) stack.getCount() * TypedItemVault.unitsPerItem(stack);
            if (types.stream().noneMatch(type -> ItemStack.isSameItemSameComponents(type, stack))) {
                types.add(stack);
            }
        }
        return types.size() <= typeLimit && units <= unitLimit;
    }

    // ---- payment ----

    /** Upgrade items in the player's inventory, off hand included. */
    public static int countItems(Player player, Item item) {
        Inventory inventory = player.getInventory();
        int count = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.is(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    /** Takes {@code amount} items, from the held stacks first. Call only after {@link #countItems} confirmed enough. */
    private static void takeItems(Player player, Item item, int amount) {
        int remaining = amount;
        for (InteractionHand hand : InteractionHand.values()) {
            remaining -= take(player.getItemInHand(hand), item, remaining);
        }
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize() && remaining > 0; i++) {
            remaining -= take(inventory.getItem(i), item, remaining);
        }
        inventory.setChanged();
    }

    private static int take(ItemStack stack, Item item, int amount) {
        if (amount <= 0 || !stack.is(item)) {
            return 0;
        }
        int taken = Math.min(amount, stack.getCount());
        stack.shrink(taken);
        return taken;
    }

    // ---- conversion ----

    /**
     * Converts the structure, server side. The plan must come from {@link #analyse} this tick and report
     * {@link Status#CAN_UPGRADE}.
     */
    public static void perform(ServerLevel level, ServerPlayer player, Plan plan) {
        List<ItemStack> contents = plan.contents();
        if (contents == null) {
            return;
        }
        if (plan.cost() > 0) {
            takeItems(player, plan.upgradeItem(), plan.cost());
        }

        BlockState newState = plan.target().defaultBlockState()
                .setValue(TypedItemVaultBlock.AXIS, plan.axis())
                .setValue(TypedItemVaultBlock.LARGE, plan.width() > 2);

        for (BlockPos part : plan.parts()) {
            level.removeBlockEntity(part);
        }

        for (BlockPos part : plan.parts()) {
            level.setBlock(part, newState, Block.UPDATE_ALL | Block.UPDATE_MOVE_BY_PISTON);
        }
        if (!TypedItemVaultBlockEntity.formExactStructure(level, plan.controllerPos(), plan.width(), plan.length(),
                plan.parts(), contents)) {
            // Not expected; never lose the contents.
            for (ItemStack stack : contents) {
                for (int left = stack.getCount(); left > 0; left -= stack.getMaxStackSize()) {
                    Block.popResource(level, plan.controllerPos(), stack.copyWithCount(Math.min(left, stack.getMaxStackSize())));
                }
            }
        }

        for (BlockPos part : plan.parts()) {
            level.levelEvent(2001, part, Block.getId(newState));
        }
        level.playSound(null, plan.controllerPos(), SoundEvents.NETHERITE_BLOCK_PLACE, SoundSource.BLOCKS, 1, 0.8f);
        AllSoundEvents.CONFIRM.playOnServer(level, plan.controllerPos());
    }

    public static void deny(Level level, Player player, BlockPos pos, Status status) {
        player.displayClientMessage(status.message(), true);
        AllSoundEvents.DENY.playOnServer(level, pos);
    }
}
