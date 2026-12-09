package net.per.elixir.network;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.per.elixir.ElixirConfig;

import static net.per.elixir.Elixir.MOD_ID;

@EventBusSubscriber(modid = MOD_ID)
public class ElixirNetwork {
    @SubscribeEvent
    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.optional().playToClient(SyncPharmaLimitPayload.TYPE, SyncPharmaLimitPayload.CODEC,
                (payload, context) -> ElixirConfig.serverPharmaLimit = payload.limit());
        registrar.playToClient(SyncFurnaceConfigPayload.TYPE, SyncFurnaceConfigPayload.STREAM_CODEC, SyncFurnaceConfigPayload::handle);
        registrar.playToClient(OpenFurnaceSkinPayload.TYPE, OpenFurnaceSkinPayload.STREAM_CODEC, OpenFurnaceSkinPayload::handle);
        registrar.playToClient(SyncFurnaceSkinPayload.TYPE, SyncFurnaceSkinPayload.STREAM_CODEC, SyncFurnaceSkinPayload::handle);
        registrar.playToServer(SetFurnaceSkinPayload.TYPE, SetFurnaceSkinPayload.STREAM_CODEC, SetFurnaceSkinPayload::handle);
        registrar.playToServer(OpenPouchPayload.TYPE, OpenPouchPayload.STREAM_CODEC, OpenPouchPayload::handle);
        registrar.playToServer(SelectPillPayload.TYPE, SelectPillPayload.STREAM_CODEC, SelectPillPayload::handle);
        registrar.playToServer(TdpCraftPillPayload.TYPE, TdpCraftPillPayload.STREAM_CODEC, TdpCraftPillPayload::handle);
        registrar.playToServer(TdpCraftFormulaPayload.TYPE, TdpCraftFormulaPayload.STREAM_CODEC, TdpCraftFormulaPayload::handle);
    }

    public static void syncFurnaceConfigTo(ServerPlayer player) {
        if (!player.server.isDedicatedServer()) return;
        SyncPharmaLimitPayload.sendTo(player);
        PacketDistributor.sendToPlayer(player, new SyncFurnaceConfigPayload(
                ElixirConfig.maxFurnaceSize,
                ElixirConfig.multifurnaceSlotsBase,
                ElixirConfig.multifurnaceSlotsGain,
                ElixirConfig.multifurnaceSlotsCap,
                ElixirConfig.multifurnaceLightLevel
        ));
    }
}
