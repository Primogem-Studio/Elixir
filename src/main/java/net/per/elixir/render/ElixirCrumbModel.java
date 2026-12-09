package net.per.elixir.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor.ARGB32;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.per.elixir.Elixir;
import net.per.elixir.registry.ElixirDataComponents;

import java.util.concurrent.ThreadLocalRandom;

final class ElixirCrumbModel extends BakedModelWrapper<BakedModel> {
    private static final ResourceLocation PALETTE = ResourceLocation.fromNamespaceAndPath(Elixir.MOD_ID, "item/elixir_crumb_palette");
    private final ItemStack stack;

    ElixirCrumbModel(BakedModel model, ItemStack stack) {
        super(model);
        this.stack = stack.copyWithCount(1);
    }

    boolean matches(BakedModel model, ItemStack other) {
        return originalModel == model && stack.get(ElixirDataComponents.Elixir) == other.get(ElixirDataComponents.Elixir);
    }

    @Override
    public ItemOverrides getOverrides() {
        return ItemOverrides.EMPTY; // The parent has already resolved this stack's overrides.
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return getParticleIcon(ModelData.EMPTY);
    }

    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        var mc = Minecraft.getInstance();
        int color = mc.getItemColors().getColor(stack, ThreadLocalRandom.current().nextInt(4));
        var palette = mc.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(PALETTE);
        // The 256 x 256 palette stores one pixel per RGB565 color, in row-major order.
        int r = (ARGB32.red(color) * 31 + 127) / 255;
        int g = (ARGB32.green(color) * 63 + 127) / 255;
        int b = (ARGB32.blue(color) * 31 + 127) / 255;
        int index = r << 11 | g << 5 | b;
        return new PalettePixel(palette, index & 255, index >>> 8);
    }

    private static final class PalettePixel extends TextureAtlasSprite {
        private final float u;
        private final float v;

        PalettePixel(TextureAtlasSprite palette, int x, int y) {
            super(palette.atlasLocation(), palette.contents(),
                    Math.round(palette.contents().width() / (palette.getU1() - palette.getU0())),
                    Math.round(palette.contents().height() / (palette.getV1() - palette.getV0())),
                    palette.getX(), palette.getY());
            u = palette.getU((x + 0.5f) / 256);
            v = palette.getV((y + 0.5f) / 256);
        }

        // Vanilla picks a random UV rectangle for each crumb. Keep it inside this pixel.
        @Override public float getU(float offset) { return u; }
        @Override public float getV(float offset) { return v; }
    }
}
