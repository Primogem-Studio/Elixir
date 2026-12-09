package net.per.elixir.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.per.elixir.entity.ElixirProjectile;
import net.per.elixir.render.ElixirSpinModel;

public final class ElixirProjectileRenderer extends EntityRenderer<ElixirProjectile> {
    private final ItemRenderer items;

    public ElixirProjectileRenderer(EntityRendererProvider.Context context) {
        super(context);
        items = context.getItemRenderer();
    }

    @Override
    public void render(ElixirProjectile entity, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        if (entity.tickCount >= 2 || entityRenderDispatcher.camera.getEntity().distanceToSqr(entity) >= 12.25) {
            var stack = entity.getItem();
            var model = items.getModel(stack, entity.level(), null, entity.getId());
            items.render(stack, ItemDisplayContext.GROUND, false, pose, buffers, light, OverlayTexture.NO_OVERLAY,
                    ElixirSpinModel.forEntity(model, entity));
            super.render(entity, yaw, partialTick, pose, buffers, light);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(ElixirProjectile entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
