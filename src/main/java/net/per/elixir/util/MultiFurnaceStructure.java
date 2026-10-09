package net.per.elixir.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;
import net.per.elixir.ElixirConfig;
import net.per.elixir.block.ElixirFurnaceBrickBlock;
import net.per.elixir.block.entity.BrickFurnaceBlockEntity;
import net.per.elixir.block.entity.LargeFurnaceBlockEntity;
import net.per.elixir.network.OpenFurnaceSkinPayload;
import net.per.elixir.registry.ElixirBlocks;
import net.per.elixir.registry.ElixirItems;

public final class MultiFurnaceStructure {
    public static final int MIN_SIZE = 3;

    private record Bounds(BlockPos min, int size) {
        boolean contains(BlockPos pos) {
            return pos.getX() >= min.getX() && pos.getX() < min.getX() + size
                    && pos.getY() >= min.getY() && pos.getY() < min.getY() + size
                    && pos.getZ() >= min.getZ() && pos.getZ() < min.getZ() + size;
        }
    }

    private MultiFurnaceStructure() {
    }

    public static int maxSize() {
        return ElixirConfig.maxFurnaceSize;
    }

    private static Bounds scan(Level level, BlockPos pos) {
        int max = maxSize();
        int width = 2 * max - 1;
        var origin = pos.offset(1 - max, 1 - max, 1 - max);
        int[][][] cubes = new int[width + 1][width + 1][width + 1];
        Bounds best = null;
        for (int x = 1; x <= width; x++)
            for (int y = 1; y <= width; y++)
                for (int z = 1; z <= width; z++) {
                    var p = origin.offset(x - 1, y - 1, z - 1);
                    if (!level.hasChunkAt(p) || !isUnformedBrick(level, p)) continue;
                    // Largest solid cube ending at p; extra connected bricks do not define its bounds.
                    int n = Math.min(cubes[x - 1][y][z], cubes[x][y - 1][z]);
                    n = Math.min(n, cubes[x][y][z - 1]);
                    n = Math.min(n, cubes[x - 1][y - 1][z]);
                    n = Math.min(n, cubes[x - 1][y][z - 1]);
                    n = Math.min(n, cubes[x][y - 1][z - 1]);
                    n = Math.min(n, cubes[x - 1][y - 1][z - 1]);
                    cubes[x][y][z] = n = Math.min(max, n + 1);
                    if (n < MIN_SIZE || best != null && n <= best.size()) continue;
                    var candidate = new Bounds(p.offset(1 - n, 1 - n, 1 - n), n);
                    if (candidate.contains(pos)) best = candidate;
                }
        return best;
    }

    public static boolean tryForm(Level level, BlockPos pos, Direction facing) {
        if (level.isClientSide) return false;
        if (!isUnformedBrick(level, pos)) return false;
        var b = scan(level, pos);
        if (b == null) return false;
        int n = b.size();
        var min = b.min();

        BlockPos center = centerOf(min, n);
        level.setBlockAndUpdate(center, ElixirBlocks.elixir_furnace_core.get().defaultBlockState());
        if (!(level.getBlockEntity(center) instanceof LargeFurnaceBlockEntity lbe)) {
            level.setBlockAndUpdate(center, ElixirBlocks.elixir_furnace_brick.get().defaultBlockState());
            return false;
        }
        lbe.init(n, facing);
        var formed = ElixirBlocks.elixir_furnace_brick.get().defaultBlockState()
                .setValue(ElixirFurnaceBrickBlock.FORMED, true);
        for (int x = 0; x < n; x++)
            for (int y = 0; y < n; y++)
                for (int z = 0; z < n; z++) {
                    var p = min.offset(x, y, z);
                    if (p.equals(center)) continue;
                    level.setBlockAndUpdate(p, formed);
                    if (x == 0 || x == n - 1 || y == 0 || y == n - 1 || z == 0 || z == n - 1) {
                        var be = new BrickFurnaceBlockEntity(p, formed);
                        level.setBlockEntity(be);
                        be.setChanged();
                    }
                }
        level.sendBlockUpdated(center, level.getBlockState(center), level.getBlockState(center), Block.UPDATE_CLIENTS);
        level.playSound(null, center, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.0f, 1.0f);
        return true;
    }

    public static BlockPos centerOf(BlockPos min, int n) {
        int half = (n - 1) / 2;
        return min.offset(half, half, half);
    }

    public static BlockPos findCore(Level level, BlockPos pos) {
        if (!isFormedPart(level, pos)) return null;
        return findContainingCore(level, pos);
    }

    private static BlockPos findContainingCore(Level level, BlockPos pos) {
        int radius = maxSize() / 2;
        for (int cx = (pos.getX() - radius) >> 4; cx <= (pos.getX() + radius) >> 4; cx++)
            for (int cz = (pos.getZ() - radius) >> 4; cz <= (pos.getZ() + radius) >> 4; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                for (var be : level.getChunk(cx, cz).getBlockEntities().values()) {
                    if (!(be instanceof LargeFurnaceBlockEntity lbe) || lbe.disposed) continue;
                    int half = (lbe.size() - 1) / 2;
                    var bounds = new Bounds(lbe.getBlockPos().offset(-half, -half, -half), lbe.size());
                    if (bounds.contains(pos)) return lbe.getBlockPos();
                }
            }
        return null;
    }

    public static void dissolve(Level level, BlockPos corePos, BlockPos dropPos) {
        if (level.isClientSide) return;
        if (level.getBlockEntity(corePos) instanceof LargeFurnaceBlockEntity lbe) {
            dissolveCore(level, lbe, dropPos);
            return;
        }
        onPartRemoved(level, corePos, dropPos);
    }

    public static void dissolve(Level level, LargeFurnaceBlockEntity lbe, BlockPos dropPos) {
        if (level.isClientSide) return;
        dissolveCore(level, lbe, dropPos);
    }

    public static void onPartRemoved(Level level, BlockPos brokenPos, BlockPos dropPos) {
        if (level.isClientSide) return;
        // The removed position still belongs to its original cube, never to a touching neighbour.
        var corePos = findContainingCore(level, brokenPos);
        if (corePos != null && level.getBlockEntity(corePos) instanceof LargeFurnaceBlockEntity lbe) {
            dissolveCore(level, lbe, dropPos);
        }
    }

    private static void dissolveCore(Level level, LargeFurnaceBlockEntity lbe, BlockPos dropPos) {
        if (lbe.disposed) return;
        lbe.disposed = true;
        Containers.dropContents(level, dropPos, lbe);
        int n = lbe.size();
        int half = (n - 1) / 2;
        var min = lbe.getBlockPos().offset(-half, -half, -half);
        convertRegion(level, min, n, n, n);
        level.playSound(null, min, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 1.0f, 1.0f);
    }

    private static void convertRegion(Level level, BlockPos min, int sx, int sy, int sz) {
        for (int x = 0; x < sx; x++)
            for (int y = 0; y < sy; y++)
                for (int z = 0; z < sz; z++) {
                    var p = min.offset(x, y, z);
                    if (!isActivePart(level.getBlockState(p))) continue;
                    level.setBlock(p, ElixirBlocks.elixir_furnace_brick.get().defaultBlockState(), 2);
                    level.removeBlockEntity(p);
                }
    }

    private static boolean isActivePart(BlockState state) {
        if (state.is(ElixirBlocks.elixir_furnace_core.get())) return true;
        return state.is(ElixirBlocks.elixir_furnace_brick.get())
                && state.getValue(ElixirFurnaceBrickBlock.FORMED);
    }

    public static ItemInteractionResult handleUseItemOn(Level level, BlockPos pos, Player player, ItemStack stack) {
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (stack.is(ElixirItems.dan_form_seal)) {
            if (!isFormedPart(level, pos)) {
                player.displayClientMessage(Component.translatable("message.elixir.seal.invalid"), true);
                return ItemInteractionResult.SUCCESS;
            }
            var core = findCore(level, pos);
            if (core == null || !(level.getBlockEntity(core) instanceof LargeFurnaceBlockEntity be)) {
                player.displayClientMessage(Component.translatable("message.elixir.seal.invalid"), true);
                return ItemInteractionResult.SUCCESS;
            }
            if (player instanceof ServerPlayer sp) {
                PacketDistributor.sendToPlayer(sp, new OpenFurnaceSkinPayload(be.size(), be.getBlockPos()));
                level.playSound(null, core, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 1.0f, 1.0f);
            }
            return ItemInteractionResult.SUCCESS;
        }
        if (stack.is(Items.FLINT_AND_STEEL)) {
            var core = findCore(level, pos);
            if (core != null && level.getBlockEntity(core) instanceof LargeFurnaceBlockEntity be) {
                if (be.start(level, player)) {
                    level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0f, 1.0f);
                    return ItemInteractionResult.SUCCESS;
                }
                player.sendSystemMessage(Component.translatable("message.elixir_furnace.failed"));
                return ItemInteractionResult.SUCCESS;
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (stack.is(ElixirItems.handheld_fan)) {
            if (!isFormedPart(level, pos)) {
                if (tryForm(level, pos, player.getDirection())) {
                    level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.0f, 1.0f);
                    return ItemInteractionResult.SUCCESS;
                }
                player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f, 1.0f);
                player.sendSystemMessage(Component.translatable("message.elixir_multifurnace.invalid"));
                return ItemInteractionResult.SUCCESS;
            }
            var core = findCore(level, pos);
            if (core != null && level.getBlockEntity(core) instanceof LargeFurnaceBlockEntity be) {
                int delta = be.started() ? level.random.nextInt(1, 50) : -3;
                be.temperature += delta;
                if (delta <= 24)
                    level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.8f, 1.0f);
                else
                    level.playSound(null, pos, SoundEvents.BLAZE_SHOOT, SoundSource.BLOCKS, 0.8f, 0.9f + level.random.nextFloat() * 0.2f);
                level.sendBlockUpdated(core, level.getBlockState(core), level.getBlockState(core), Block.UPDATE_CLIENTS);
                return ItemInteractionResult.SUCCESS;
            }
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    public static InteractionResult handleUseWithoutItem(Level level, BlockPos pos, Player player, boolean formed) {
        if (!formed) return InteractionResult.PASS;
        if (player.isSpectator()) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        var core = findCore(level, pos);
        if (core != null && level.getBlockEntity(core) instanceof LargeFurnaceBlockEntity be) {
            player.openMenu(be, buf -> buf.writeInt(be.size()));
            level.playSound(null, pos, SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 1.0f, 1.0f);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    public static boolean isUnformedBrick(Level level, BlockPos pos) {
        var s = level.getBlockState(pos);
        return s.is(ElixirBlocks.elixir_furnace_brick.get()) && !s.getValue(ElixirFurnaceBrickBlock.FORMED);
    }

    public static boolean isFormedPart(Level level, BlockPos pos) {
        var s = level.getBlockState(pos);
        if (s.is(ElixirBlocks.elixir_furnace_core.get())) return true;
        return s.is(ElixirBlocks.elixir_furnace_brick.get()) && s.getValue(ElixirFurnaceBrickBlock.FORMED);
    }
}
