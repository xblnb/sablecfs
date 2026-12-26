package dev.electromagnetic.sablecfs.network;

import dev.electromagnetic.sablecfs.sablecfs;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record ElectronGunBeamPayload(UUID shooter, List<Vec3> points, int lifeTicks)
        implements CustomPacketPayload {
    public static final int MAX_POINTS = 512;
    public static final Type<ElectronGunBeamPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(sablecfs.MOD_ID, "electron_gun_beam"));
    public static final StreamCodec<ByteBuf, ElectronGunBeamPayload> CODEC = StreamCodec.of(
            ElectronGunBeamPayload::write, ElectronGunBeamPayload::read);

    public ElectronGunBeamPayload {
        if (shooter == null || points == null || points.size() < 2 || points.size() > MAX_POINTS) {
            throw new IllegalArgumentException("beam needs a shooter and 2..512 points");
        }
        if (!(lifeTicks > 0) || lifeTicks > 200) {
            throw new IllegalArgumentException("beam lifetime must be 1..200 ticks");
        }
        points = List.copyOf(points);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(final ByteBuf buffer, final ElectronGunBeamPayload payload) {
        buffer.writeLong(payload.shooter.getMostSignificantBits());
        buffer.writeLong(payload.shooter.getLeastSignificantBits());
        buffer.writeInt(payload.lifeTicks);
        buffer.writeInt(payload.points.size());
        for (final Vec3 point : payload.points) {
            buffer.writeDouble(point.x);
            buffer.writeDouble(point.y);
            buffer.writeDouble(point.z);
        }
    }

    private static ElectronGunBeamPayload read(final ByteBuf buffer) {
        final UUID shooter = new UUID(buffer.readLong(), buffer.readLong());
        final int lifeTicks = buffer.readInt();
        final int count = buffer.readInt();
        if (count < 2 || count > MAX_POINTS) {
            throw new IllegalArgumentException("invalid beam point count: " + count);
        }
        final List<Vec3> points = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            points.add(new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()));
        }
        return new ElectronGunBeamPayload(shooter, points, lifeTicks);
    }
}
