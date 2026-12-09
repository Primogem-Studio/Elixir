package net.per.elixir.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.per.elixir.ElixirConfig;

import static net.per.elixir.Elixir.MOD_ID;

public record SyncPharmaLimitPayload(int limit) implements CustomPacketPayload {
    public static final Type<SyncPharmaLimitPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MOD_ID, "pharma_limit"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SyncPharmaLimitPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, SyncPharmaLimitPayload::limit, SyncPharmaLimitPayload::new);

    public static void sendTo(ServerPlayer player) {
        if (NetworkRegistry.hasChannel(player.connection, TYPE.id())) {
            PacketDistributor.sendToPlayer(player, new SyncPharmaLimitPayload(ElixirConfig.pharmaLimited));
        }
    }

    @Override
    public Type<SyncPharmaLimitPayload> type() {
        return TYPE;
    }
}
