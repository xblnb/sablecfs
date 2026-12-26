package dev.electromagnetic.sablecfs.network;

import dev.electromagnetic.sablecfs.sablecfs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.joml.Vector3d;

import java.util.List;
import java.util.UUID;

public final class ElectronGunNetwork {
    private ElectronGunNetwork() {
    }

    public static void onRegisterPayloads(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar(sablecfs.MOD_ID);
        registrar.playToClient(ElectronGunSelectionPayload.TYPE, ElectronGunSelectionPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (FMLEnvironment.dist.isClient()) {
                        dev.electromagnetic.sablecfs.client.ElectronGunClientState.acceptSelection(payload);
                    }
                }));
        registrar.playToClient(ElectronGunBeamPayload.TYPE, ElectronGunBeamPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (FMLEnvironment.dist.isClient()) {
                        dev.electromagnetic.sablecfs.client.ElectronGunClientState.acceptBeam(payload);
                    }
                }));
    }

    public static void sendSelection(final ServerLevel level, final UUID shooter,
                                     final UUID subLevel, final Vector3d localAnchor) {
        final ElectronGunSelectionPayload payload =
                new ElectronGunSelectionPayload(shooter, subLevel, localAnchor, true);
        for (final ServerPlayer viewer : level.players()) {
            PacketDistributor.sendToPlayer(viewer, payload);
        }
    }

    public static void sendSelectionCleared(final ServerLevel level, final UUID shooter) {
        final ElectronGunSelectionPayload payload =
                new ElectronGunSelectionPayload(shooter, null, null, false);
        for (final ServerPlayer viewer : level.players()) {
            PacketDistributor.sendToPlayer(viewer, payload);
        }
    }

    public static void sendBeam(final ServerLevel level, final UUID shooter,
                                final List<Vec3> points, final int lifeTicks) {
        final ElectronGunBeamPayload payload = new ElectronGunBeamPayload(shooter, points, lifeTicks);
        for (final ServerPlayer viewer : level.players()) {
            PacketDistributor.sendToPlayer(viewer, payload);
        }
    }
}
