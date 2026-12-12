package net.per.elixir.registry.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.per.elixir.registry.ElixirRegistries;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static net.per.elixir.Elixir.MOD_ID;

public record FurnaceVisual(
        Optional<ResourceLocation> model,
        Optional<ResourceLocation> texture,
        Optional<ResourceLocation> coverModel,
        Optional<ResourceLocation> coverTexture,
        Optional<ResourceLocation> activeTexture,
        Optional<Integer> activeColor,
        Map<Integer, FurnaceVisual> tiers,
        boolean random,
        int fixed,
        List<FurnaceVisual> options,
        Optional<List<ResourceLocation>> preservedTextures,
        Optional<Map<ResourceLocation, ResourceLocation>> texturePresets
) {
    public FurnaceVisual {
        preservedTextures = preservedTextures.map(List::copyOf);
        texturePresets = texturePresets.map(Map::copyOf);
    }

    public static final ResourceLocation DEFAULT_ID = ResourceLocation.fromNamespaceAndPath(MOD_ID, "default");
    public static final ResourceLocation FALLBACK_ID = ResourceLocation.fromNamespaceAndPath(MOD_ID, "elixir");
    public static final ResourceLocation DEFAULT_ACTIVE_TEXTURE = ResourceLocation.withDefaultNamespace("block/lava_flow");

    private static final Map<Integer, ResourceLocation> BUILTIN_TIER_MODELS = Map.of(
            7, ResourceLocation.fromNamespaceAndPath(MOD_ID, "block/solar_furnace_body"),
            31, ResourceLocation.fromNamespaceAndPath(MOD_ID, "block/elixir_furnace_test"));

    private record LegacyTextures(ResourceLocation body, ResourceLocation cover) {
        private LegacyTextures(String namespace, String body, String cover) {
            this(ResourceLocation.fromNamespaceAndPath(namespace, "block/" + body),
                    ResourceLocation.fromNamespaceAndPath(namespace, "block/" + cover));
        }
    }

    private static final Map<LegacyTextures, String> LEGACY_SKINS = Map.of(
            new LegacyTextures(MOD_ID, "elixir_furnace2", "elixir_furnace_cover2"), "solar",
            new LegacyTextures(MOD_ID, "elixir_furnace_tealx1", "elixir_furnace_cover_tealx1"), "tidal",
            new LegacyTextures("create", "elixir_furnace_create", "elixir_furnace_cover_create"), "brass",
            new LegacyTextures("ae2", "elixir_furnace_appliedenergistics2", "elixir_furnace_cover_appliedenergistics2"), "fluix",
            new LegacyTextures("ae2", "elixir_furnace_appliedenergistics2", "elixir_furnace_cover_appliedenergistics2_2"), "fluix",
            new LegacyTextures("ae2", "elixir_furnace_ae2_machine", "elixir_furnace_cover_ae2_machine"), "fluix");

    public static final Codec<Integer> COLOR = Codec.withAlternative(
            Codec.STRING.xmap(FurnaceVisual::parseColor, c -> "#" + String.format("%06X", c & 0xFFFFFF)),
            Codec.INT
    );

    public static final Codec<FurnaceVisual> CODEC = Codec.recursive(
            "elixir:furnace_visual",
            self -> RecordCodecBuilder.create(instance -> instance.group(
                    ResourceLocation.CODEC.lenientOptionalFieldOf("model").forGetter(FurnaceVisual::model),
                    ResourceLocation.CODEC.lenientOptionalFieldOf("texture").forGetter(FurnaceVisual::texture),
                    ResourceLocation.CODEC.lenientOptionalFieldOf("cover_model").forGetter(FurnaceVisual::coverModel),
                    ResourceLocation.CODEC.lenientOptionalFieldOf("cover_texture").forGetter(FurnaceVisual::coverTexture),
                    ResourceLocation.CODEC.lenientOptionalFieldOf("active_texture").forGetter(FurnaceVisual::activeTexture),
                    COLOR.lenientOptionalFieldOf("active_color").forGetter(FurnaceVisual::activeColor),
                    Codec.unboundedMap(Codec.STRING.xmap(Integer::parseInt, String::valueOf), self)
                            .lenientOptionalFieldOf("tiers", Map.of()).forGetter(FurnaceVisual::tiers),
                    Codec.BOOL.lenientOptionalFieldOf("random", false).forGetter(FurnaceVisual::random),
                    Codec.INT.lenientOptionalFieldOf("fixed", 0).forGetter(FurnaceVisual::fixed),
                    self.listOf().lenientOptionalFieldOf("options", List.of()).forGetter(FurnaceVisual::options),
                    ResourceLocation.CODEC.listOf().optionalFieldOf("preserved_textures").forGetter(FurnaceVisual::preservedTextures),
                    Codec.unboundedMap(ResourceLocation.CODEC, ResourceLocation.CODEC).optionalFieldOf("texture_presets").forGetter(FurnaceVisual::texturePresets)
            ).apply(instance, FurnaceVisual::new))
    );

    private static int parseColor(String s) {
        var hex = s.startsWith("#") ? s.substring(1) : s.startsWith("0x") ? s.substring(2) : s;
        return (int) Long.parseLong(hex, 16);
    }

    public FurnaceVisual select(int size, long seed) {
        var tier = tiers.get(size);
        // The built-in tier models are complete skins. Do not mix in a random lid or shader.
        if (tier != null && tier.model.isPresent() && tier.model.get().equals(BUILTIN_TIER_MODELS.get(size))) {
            return merge(tier);
        }
        var part = this;
        if (!options.isEmpty()) {
            var index = random ? (int) Math.floorMod(mix(seed), options.size()) : Math.clamp(fixed, 0, options.size() - 1);
            part = part.merge(options.get(index));
        }
        if (tier != null) part = part.merge(tier);
        return part;
    }

    private static long mix(long x) {
        x ^= x >>> 33;
        x *= 0xff51afd7ed558ccdL;
        x ^= x >>> 33;
        x *= 0xc4ceb9fe1a85ec53L;
        x ^= x >>> 33;
        return x;
    }

    public FurnaceVisual merge(FurnaceVisual other) {
        return new FurnaceVisual(
                other.model.isPresent() ? other.model : model,
                other.texture.isPresent() ? other.texture : texture,
                other.coverModel.isPresent() ? other.coverModel : coverModel,
                other.coverTexture.isPresent() ? other.coverTexture : coverTexture,
                other.activeTexture.isPresent() ? other.activeTexture : activeTexture,
                other.activeColor.isPresent() ? other.activeColor : activeColor,
                tiers, random, fixed, options,
                other.preservedTextures.isPresent() ? other.preservedTextures : preservedTextures,
                other.texturePresets.isPresent() ? other.texturePresets : texturePresets);
    }

    public FurnaceVisual flattened() {
        return new FurnaceVisual(model, texture, coverModel, coverTexture, activeTexture, activeColor,
                Map.of(), false, 0, List.of(), preservedTextures, texturePresets);
    }

    // Old seals stored the texture pair itself. Only upgrade complete built-in pairs.
    public FurnaceVisual upgradePinnedSkin() {
        if (model.isPresent() || coverModel.isPresent() || texture.isEmpty() || coverTexture.isEmpty()
                || preservedTextures.isPresent() || texturePresets.isPresent()) return this;
        var style = LEGACY_SKINS.get(new LegacyTextures(texture.get(), coverTexture.get()));
        if (style == null) return this;
        var atlas = ResourceLocation.fromNamespaceAndPath(MOD_ID, "block/" + style + "_furnace");
        return new FurnaceVisual(Optional.of(atlas.withSuffix("_body")), Optional.empty(),
                Optional.of(atlas.withSuffix("_cover")), Optional.empty(), activeTexture, activeColor,
                tiers, random, fixed, options, Optional.of(List.of(atlas)), texturePresets);
    }

    public FurnaceVisual withModelDefaults(FurnaceVisual defaults) {
        if (model.isEmpty() || !model.equals(defaults.model)) return this;
        return new FurnaceVisual(model, texture, coverModel.isPresent() ? coverModel : defaults.coverModel,
                coverTexture, activeTexture, activeColor, tiers, random, fixed, options,
                preservedTextures.isPresent() ? preservedTextures : defaults.preservedTextures,
                texturePresets.isPresent() ? texturePresets : defaults.texturePresets);
    }

    public FurnaceVisual resolveModelDefaults(Level level) {
        if (model.isEmpty() || texturePresets.isPresent() && preservedTextures.isPresent() && coverModel.isPresent()) return this;
        var registry = level.registryAccess().registry(ElixirRegistries.FURNACE_VISUAL).orElse(null);
        if (registry == null) return this;
        for (var entry : registry) {
            var defaults = entry.findModel(model.get());
            if (defaults != null) return withModelDefaults(defaults);
        }
        return this;
    }

    private FurnaceVisual findModel(ResourceLocation id) {
        if (model.filter(id::equals).isPresent()) return this;
        for (var option : options) {
            var found = merge(option).flattened();
            if (found.model.filter(id::equals).isPresent()) return found;
            found = option.findModel(id);
            if (found != null) return found;
        }
        for (var tier : tiers.values()) {
            var found = merge(tier).flattened();
            if (found.model.filter(id::equals).isPresent()) return found;
        }
        return null;
    }

    public static FurnaceVisual getDefault(Level level) {
        var registry = level.registryAccess().registry(ElixirRegistries.FURNACE_VISUAL).orElse(null);
        if (registry == null) return null;
        var base = registry.get(DEFAULT_ID);
        if (base == null) base = registry.get(FALLBACK_ID);
        if (base == null) for (var entry : registry) {
            base = entry;
            break;
        }
        return aggregate(base, registry);
    }

    private static FurnaceVisual aggregate(FurnaceVisual base, Registry<FurnaceVisual> registry) {
        var baseFields = base == null ? new FurnaceVisual(
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), Map.of(), false, 0, List.of(), Optional.empty(), Optional.empty()) : base;
        var options = new LinkedHashSet<>(baseFields.options());
        var tiers = new LinkedHashMap<>(baseFields.tiers());
        for (var entry : registry) {
            if (entry.random()) options.addAll(entry.options());
            for (var tier : entry.tiers().entrySet()) tiers.putIfAbsent(tier.getKey(), tier.getValue());
        }
        return new FurnaceVisual(
                baseFields.model(), baseFields.texture(), baseFields.coverModel(), baseFields.coverTexture(),
                baseFields.activeTexture(), baseFields.activeColor(),
                tiers, true, 0, List.copyOf(options), baseFields.preservedTextures(), baseFields.texturePresets());
    }
}
