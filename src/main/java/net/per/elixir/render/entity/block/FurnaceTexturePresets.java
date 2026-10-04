package net.per.elixir.render.entity.block;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.per.elixir.block.entity.LargeFurnaceBlockEntity;
import net.per.elixir.item.ElixirItem;
import net.per.elixir.registry.data.FurnaceVisual;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.function.IntSupplier;

/** Client-side texture presets. Register extensions during client setup. */
public final class FurnaceTexturePresets {
    private static final Map<ResourceLocation, Preset> PRESETS = new ConcurrentHashMap<>();

    static {
        registerColor(ResourceLocation.fromNamespaceAndPath("elixir", "elixir_grade"), context -> {
            var elixir = context.furnace() == null ? null : context.furnace().predictedElixir();
            return elixir == null ? 0xFFFFFFFF : ElixirItem.getColor(elixir);
        });
    }

    private FurnaceTexturePresets() {}

    @FunctionalInterface
    public interface Preset {
        void render(Context context);
    }

    /** Draw affects only faces referencing the configured texture; RGB uses the model's tintindex. */
    public record Context(LargeFurnaceBlockEntity furnace, float partialTick, PoseStack pose,
                          VertexConsumer buffer, BlockState state, BakedModel model, int light, int overlay) {
        public void draw(int color) {
            Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffer,
                    state, model, ((color >>> 16) & 255) / 255f, ((color >>> 8) & 255) / 255f,
                    (color & 255) / 255f, light, overlay);
        }
    }

    public static void register(ResourceLocation id, Preset preset) {
        if (PRESETS.putIfAbsent(Objects.requireNonNull(id), Objects.requireNonNull(preset)) != null)
            throw new IllegalArgumentException("Duplicate furnace texture preset: " + id);
    }

    public static void registerColor(ResourceLocation id, ToIntFunction<Context> color) {
        Objects.requireNonNull(color);
        var cache = new java.util.WeakHashMap<LargeFurnaceBlockEntity, ColorSample>();
        register(id, context -> {
            var furnace = context.furnace();
            if (furnace == null || furnace.getLevel() == null) {
                context.draw(-1);
                return;
            }
            long tick = furnace.getLevel().getGameTime();
            var sample = cache.computeIfAbsent(furnace, ignored -> new ColorSample());
            context.draw(sample.sample(tick, context.partialTick(), () -> color.applyAsInt(context)));
        });
    }

    static final class ColorSample {
        private long tick;
        private int from = -1;
        private int target = -1;
        private double transitionStart;
        private boolean initialized;

        int sample(long now, float partialTick, IntSupplier compute) {
            double time = now + Math.clamp(partialTick, 0f, 1f);
            if (!initialized || now < tick || now - tick >= 5) {
                int next = compute.getAsInt();
                if (!initialized || now < tick) {
                    from = -1;
                    target = next;
                    transitionStart = time;
                } else if (next != target) {
                    from = interpolated(time);
                    target = next;
                    transitionStart = time;
                }
                tick = now;
                initialized = true;
            }
            return interpolated(time);
        }

        private int interpolated(double time) {
            double t = Math.clamp((time - transitionStart) / 5.0, 0.0, 1.0);
            t = t * t * (3.0 - 2.0 * t);
            int color = 0xFF000000;
            for (int shift = 0; shift <= 16; shift += 8) {
                int start = (from >>> shift) & 255;
                int end = (target >>> shift) & 255;
                color |= (int) Math.round(start + (end - start) * t) << shift;
            }
            return color;
        }
    }

    public static List<ResourceLocation> preservedTextures(FurnaceVisual visual) {
        if (visual == null) return List.of();
        var textures = new java.util.LinkedHashSet<>(visual.preservedTextures().orElse(List.of()));
        textures.addAll(visual.texturePresets().orElse(Map.of()).keySet());
        return List.copyOf(textures);
    }

    public static void render(FurnaceVisual visual, LargeFurnaceBlockEntity furnace, float partialTick,
                              PoseStack pose, VertexConsumer buffer, BlockState state, BakedModel model,
                              int light, int overlay) {
        var presets = visual == null ? Map.<ResourceLocation, ResourceLocation>of() : visual.texturePresets().orElse(Map.of());
        new Context(furnace, partialTick, pose, buffer, state,
                presets.isEmpty() ? model : filter(model, texture -> !presets.containsKey(texture)), light, overlay).draw(-1);
        presets.forEach((texture, id) -> {
            var context = new Context(furnace, partialTick, pose, buffer, state,
                    filter(model, texture::equals), light, overlay);
            var preset = PRESETS.get(id);
            if (preset == null) context.draw(-1);
            else preset.render(context);
        });
    }

    private static BakedModel filter(BakedModel model, Predicate<ResourceLocation> keep) {
        return new BakedModelWrapper<>(model) {
            @Override
            public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
                return originalModel.getQuads(state, side, random).stream()
                        .filter(quad -> keep.test(quad.getSprite().contents().name())).toList();
            }

            @Override
            public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random,
                    net.neoforged.neoforge.client.model.data.ModelData data,
                    net.minecraft.client.renderer.RenderType renderType) {
                return originalModel.getQuads(state, side, random, data, renderType).stream()
                        .filter(quad -> keep.test(quad.getSprite().contents().name())).toList();
            }
        };
    }
}
