package net.per.elixir.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.per.elixir.registry.ElixirDataComponents;
import org.joml.Quaternionf;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

public final class ElixirSpinModel extends BakedModelWrapper<BakedModel> {
    private static final WeakHashMap<Entity, Animated> views = new WeakHashMap<>();
    private ElixirCrumbModel lastCrumbModel;

    private final ItemOverrides overrides = new ItemOverrides() {
        @Override
        public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level,
                                  @Nullable LivingEntity holder, int seed) {
            var resolved = originalModel.getOverrides().resolve(originalModel, stack, level, holder, seed);
            if (resolved == null) return null;
            if (holder != null) return forEntity(resolved, holder);
            if (stack.getEntityRepresentation() instanceof ItemEntity drop) return forEntity(resolved, drop);
            if (level != null && seed == 0 && stack.has(ElixirDataComponents.Elixir)) {
                if (lastCrumbModel == null || !lastCrumbModel.matches(resolved, stack)) {
                    lastCrumbModel = new ElixirCrumbModel(resolved, stack);
                }
                return lastCrumbModel;
            }
            return resolved;
        }
    };

    public ElixirSpinModel(BakedModel original) {
        super(original);
    }

    @Override
    public ItemOverrides getOverrides() {
        return overrides;
    }

    public static BakedModel forEntity(BakedModel model, Entity entity) {
        var view = views.get(entity);
        if (view == null || view.base() != model) {
            view = new Animated(model, entity);
            views.put(entity, view);
        }
        return view;
    }

    private static final class Animated extends BakedModelWrapper<BakedModel> {
        private final WeakReference<Entity> owner;
        private final int rightSeed;
        private final int leftSeed;

        Animated(BakedModel model, Entity entity) {
            super(model);
            owner = new WeakReference<>(entity);
            int seed = entity.getUUID().hashCode();
            rightSeed = Mth.murmurHash3Mixer(seed);
            leftSeed = Mth.murmurHash3Mixer(~seed);
        }

        BakedModel base() {
            return originalModel;
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
            Entity entity = owner.get();
            boolean held = context.firstPerson() || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                    || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            if (entity == null || !(held || context == ItemDisplayContext.GROUND)) {
                return originalModel.applyTransform(context, pose, leftHand);
            }
            float partial = Minecraft.getInstance().getTimer()
                    .getGameTimeDeltaPartialTick(!entity.level().tickRateManager().isEntityFrozen(entity));
            if (context == ItemDisplayContext.GROUND && entity instanceof ItemEntity drop) {
                // The dropped-item renderer already added its own, faster yaw.
                pose.mulPose(Axis.YP.rotation(-drop.getSpin(partial)));
            }
            var transformed = originalModel.applyTransform(context, pose, leftHand);
            int seed = leftHand ? leftSeed : rightSeed;
            double age = entity.tickCount + (double) partial;
            double speed = (0.75 + (seed >>> 25) / 256.0) * Mth.DEG_TO_RAD;
            if ((seed & 1) != 0) speed = -speed;
            float yaw = (float) (((seed & 255) * Math.TAU / 256 + age * speed) % Math.TAU);
            float pitch = (float) (((seed >>> 8 & 255) * Math.TAU / 256 + age * speed * 0.45) % Math.TAU);
            float roll = (seed >>> 16 & 255) * Mth.TWO_PI / 256;
            // Model centre (7.5, 4.5, 7.5), relative to ItemRenderer's (8, 8, 8) origin.
            pose.rotateAround(new Quaternionf().rotationYXZ(yaw, pitch, roll), -0.5f / 16, -3.5f / 16, -0.5f / 16);
            return transformed;
        }
    }
}
