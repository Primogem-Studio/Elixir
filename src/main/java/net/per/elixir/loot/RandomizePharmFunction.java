package net.per.elixir.loot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.per.elixir.data.ElixirComponent;
import net.per.elixir.item.ElixirItem;
import net.per.elixir.registry.ElixirDataComponents;
import net.per.elixir.registry.ElixirLootFunctions;
import net.per.elixir.util.ElixirMath;

import java.util.List;

public class RandomizePharmFunction extends LootItemConditionalFunction {
    public static final MapCodec<RandomizePharmFunction> CODEC = RecordCodecBuilder.mapCodec(
            instance -> commonFields(instance)
                    .and(Codec.BOOL.optionalFieldOf("negative", false).forGetter(function -> function.negative))
                    .apply(instance, RandomizePharmFunction::new));
    private static final int MAX_PHARM = 700;
    private final boolean negative;

    private RandomizePharmFunction(List<LootItemCondition> conditions, boolean negative) {
        super(conditions);
        this.negative = negative;
    }

    @Override
    public LootItemFunctionType<RandomizePharmFunction> getType() {
        return ElixirLootFunctions.RANDOMIZE_PHARM.get();
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        var component = stack.get(ElixirDataComponents.Elixir);
        if (component != null) {
            var random = context.getRandom();
            int limit = negative ? 200 : MAX_PHARM;
            int pharm = 1 + Math.min(random.nextInt(limit), random.nextInt(limit));
            if (negative) {
                int target = -pharm;
                // Invert the monotonic auxiliary-material calculation so bonuses cannot make poison positive.
                int low = Integer.MIN_VALUE;
                int high = 0;
                while (low < high) {
                    int mid = (int) (low + ((long) high - low) / 2);
                    if (ElixirMath.finalPharm(component.off(), mid) < target) low = mid + 1;
                    else high = mid;
                }
                pharm = low;
            }
            var randomized = new ElixirComponent(component.off(), pharm, component.main());
            stack.set(ElixirDataComponents.Elixir, randomized);
            var name = stack.get(DataComponents.ITEM_NAME);
            if (name != null) {
                stack.set(DataComponents.ITEM_NAME, name.copy().withColor(ElixirItem.getColor(randomized)));
            }
        }
        return stack;
    }
}
