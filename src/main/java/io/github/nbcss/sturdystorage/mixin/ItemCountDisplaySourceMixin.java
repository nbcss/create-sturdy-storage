package io.github.nbcss.sturdystorage.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.redstone.displayLink.source.ItemCountDisplaySource;
import io.github.nbcss.sturdystorage.content.vault.storage.SturdyVaultInventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;


@Mixin(value = ItemCountDisplaySource.class, remap = false)
abstract class ItemCountDisplaySourceMixin {

    @WrapOperation(method = "provideLine", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/items/IItemHandler;extractItem(IIZ)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack createsturdystorage$countWholeType(IItemHandler handler, int slot, int amount, boolean simulate,
                                                          Operation<ItemStack> original) {
        if (simulate && handler instanceof SturdyVaultInventory vault) {
            return vault.getStackInSlot(slot).copy();
        }
        return original.call(handler, slot, amount, simulate);
    }
}
