package dev.electromagnetic.sablecfs.network;

import dev.electromagnetic.sablecfs.sablecfs;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3d;

import java.util.UUID;

public record ElectronGunSelectionPayload(
        UUID shooter,
        UUID subLevel,
        Vector3d localAnchor,
        boolean active) implements CustomPacketPayload {

    public static final Type<ElectronGunSelectionPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(sablecfs.MOD_ID, "electron_gun_selection"));
    public static final StreamCodec<ByteBuf, ElectronGunSelectionPayload> CODEC = StreamCodec.of(
            ElectronGunSelectionPayload::write, ElectronGunSelectionPayload::read);

    public ElectronGunSelectionPayload {
        if (shooter == null) {
            throw new IllegalArgumentException("shooter is required");
        }
        if (active) {
            if (subLevel == null || localAnchor == null
                    || !(Double.isFinite(localAnchor.x) && Double.isFinite(localAnchor.y)
                    && Double.isFinite(localAnchor.z))) {
                throw new IllegalArgumentException("active selection needs a finite anchor");
            }
            localAnchor = new Vector3d(localAnchor);
        } else {
            subLevel = new UUID(0L, 0L);
            localAnchor = new Vector3d();
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(final ByteBuf buffer, final ElectronGunSelectionPayload payload) {
        buffer.writeLong(payload.shooter.getMostSignificantBits());
        buffer.writeLong(payload.shooter.getLeastSignificantBits());
        buffer.writeBoolean(payload.active);
        if (!payload.active) {
            return;
        }
        buffer.writeLong(payload.subLevel.getMostSignificantBits());
        buffer.writeLong(payload.subLevel.getLeastSignificantBits());
        buffer.writeDouble(payload.localAnchor.x);
        buffer.writeDouble(payload.localAnchor.y);
        buffer.writeDouble(payload.localAnchor.z);
    }

    private static ElectronGunSelectionPayload read(final ByteBuf buffer) {
        final UUID shooter = new UUID(buffer.readLong(), buffer.readLong());
        final boolean active = buffer.readBoolean();
        if (!active) {
            return new ElectronGunSelectionPayload(shooter, null, null, false);
        }
        final UUID subLevel = new UUID(buffer.readLong(), buffer.readLong());
        final Vector3d anchor = new Vector3d(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
        return new ElectronGunSelectionPayload(shooter, subLevel, anchor, true);
    }
}
