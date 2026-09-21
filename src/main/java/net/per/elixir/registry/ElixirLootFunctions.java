package net.per.elixir.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.per.elixir.loot.RandomizePharmFunction;

import static net.per.elixir.Elixir.MOD_ID;

public class ElixirLootFunctions {
    public static final DeferredRegister<LootItemFunctionType<?>> FUNCTIONS = DeferredRegister.create(Registries.LOOT_FUNCTION_TYPE, MOD_ID);
    public static final DeferredHolder<LootItemFunctionType<?>, LootItemFunctionType<RandomizePharmFunction>> RANDOMIZE_PHARM =
            FUNCTIONS.register("randomize_pharm", () -> new LootItemFunctionType<>(RandomizePharmFunction.CODEC));
}
