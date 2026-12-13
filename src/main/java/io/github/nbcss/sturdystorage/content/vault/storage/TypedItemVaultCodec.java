package io.github.nbcss.sturdystorage.content.vault.storage;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;


public final class TypedItemVaultCodec {

    public static final Codec<ItemStack> OVERSIZED_STACK = RecordCodecBuilder.create(instance -> instance.group(
            ItemStack.ITEM_NON_AIR_CODEC.fieldOf("id").forGetter(ItemStack::getItemHolder),
            ExtraCodecs.POSITIVE_INT.fieldOf("count").forGetter(ItemStack::getCount),
            DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY)
                    .forGetter(ItemStack::getComponentsPatch)
    ).apply(instance, ItemStack::new));

    private TypedItemVaultCodec() {
    }

    public static Tag encode(ItemStack stack, HolderLookup.Provider registries) {
        return OVERSIZED_STACK.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), stack)
                .getOrThrow();
    }

    /** Returns an empty stack if the entry can't be read (e.g. its item no longer exists). */
    public static ItemStack decode(Tag tag, HolderLookup.Provider registries) {
        if (!(tag instanceof CompoundTag)) {
            return ItemStack.EMPTY;
        }
        return OVERSIZED_STACK.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag)
                .result()
                .orElse(ItemStack.EMPTY);
    }
}
