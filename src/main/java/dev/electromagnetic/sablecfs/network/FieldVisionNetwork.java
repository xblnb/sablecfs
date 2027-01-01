package dev.electromagnetic.sablecfs.network;

import dev.electromagnetic.sablecfs.sablecfs;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Client refresh ping -> server-side solver sampling -> client-only render cache. */
public final class FieldVisionNetwork {
    private FieldVisionNetwork() {
    }

    public static void onRegisterPayloads(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar(sablecfs.MOD_ID);
        registrar.playToServer(FieldVisionRequestPayload.TYPE, FieldVisionRequestPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (!(context.player() instanceof ServerPlayer player) || payload.mode() == 0) {
                        return;
                    }
                    try {
                        PacketDistributor.sendToPlayer(player, FieldVisionServer.capture(player, payload.mode()));
                    } catch (RuntimeException error) {
                        sablecfs.LOGGER.warn("Field vision sampling failed for {}", player.getUUID(), error);
                    }
                }));
        registrar.playToClient(FieldVisionSamplesPayload.TYPE, FieldVisionSamplesPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (FMLEnvironment.dist.isClient()) {
                        dev.electromagnetic.sablecfs.client.fieldvision.FieldVisionClientState.accept(payload);
                    }
                }));
    }
}
