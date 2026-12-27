package com.zibura.better_loot_zibura.loot.util;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.zibura.better_loot_zibura.loot.unification.ItemUnificationSolver;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntry;
import net.minecraft.world.level.storage.loot.entries.UniformContainerBase;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

import java.util.Optional;
import net.minecraft.core.Holder;
import java.util.function.Consumer;

/** Check replacement rules after components bind, before the weighted draw. */
public final class ResolvedItemEntry extends UniformContainerBase {
    public static final MapCodec<ResolvedItemEntry> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("key").forGetter(e -> e.key),
            Codec.BOOL.fieldOf("unified").forGetter(e -> e.unified)
    ).and(uniformFields(i)).apply(i, ResolvedItemEntry::new));

    private final String key;
    private final boolean unified;

    private ResolvedItemEntry(String key, boolean unified, int weight, int quality,
                              Optional<Holder<LootItemCondition>> conditions, Optional<Holder<LootItemFunction>> functions) {
        super(weight, quality, conditions, functions);
        this.key = key;
        this.unified = unified;
    }

    static Builder<?> item(String id, String reference) {
        return simpleBuilder((weight, quality, conditions, functions) ->
                new ResolvedItemEntry(reference == null ? id : reference, reference != null,
                        weight, quality, conditions, functions));
    }

    @Override
    public MapCodec<ResolvedItemEntry> codec() {
        return CODEC;
    }

    private Item resolve() {
        String id = unified ? ItemUnificationSolver.resolveReference(key) : key;
        return ItemLookup.findValidItem(InjectFinalPools.normalizeItemId(id));
    }

    @Override
    public boolean expandRaw(LootContext context, Consumer<LootPoolEntry> output) {
        Item item = resolve();
        if (item == null) return false;
        output.accept(new EntryBase() {
            @Override
            public void createItemStack(Consumer<ItemStack> stacks, LootContext ctx) {
                stacks.accept(new ItemStack(item));
            }
        });
        return true;
    }

}
