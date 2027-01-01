package dev.electromagnetic.sablecfs.network;

import dev.electromagnetic.sablecfs.sablecfs;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/** Server-sampled field lines around the viewer's gaze point. Coordinates are relative to origin. */
public record FieldVisionSamplesPayload(double originX, double originY, double originZ,
                                        double eyeBMagnitude, double eyeEMagnitude,
                                        List<Line> lines) implements CustomPacketPayload {
    public static final int MAX_LINES = 64;
    public static final int MAX_POINTS_PER_LINE = 64;
    public static final Type<FieldVisionSamplesPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(sablecfs.MOD_ID, "field_vision_samples"));
    public static final StreamCodec<ByteBuf, FieldVisionSamplesPayload> CODEC = StreamCodec.of(
            FieldVisionSamplesPayload::write, FieldVisionSamplesPayload::read);

    public record Sample(float dx, float dy, float dz, float strength) {
        public Sample {
            if (!(Float.isFinite(dx) && Float.isFinite(dy) && Float.isFinite(dz)
                    && Float.isFinite(strength)) || strength < 0.0F || strength > 1.0F) {
                throw new IllegalArgumentException("invalid field vision sample");
            }
        }
    }

    /** channel 0 is B, channel 1 is E; points are ordered along the field direction. */
    public record Line(int channel, List<Sample> points) {
        public Line {
            if (channel < 0 || channel > 1 || points == null
                    || points.size() < 2 || points.size() > MAX_POINTS_PER_LINE) {
                throw new IllegalArgumentException("invalid field vision line");
            }
            points = List.copyOf(points);
        }
    }

    public FieldVisionSamplesPayload {
        if (!(Double.isFinite(originX) && Double.isFinite(originY) && Double.isFinite(originZ)
                && Double.isFinite(eyeBMagnitude) && Double.isFinite(eyeEMagnitude))
                || eyeBMagnitude < 0.0 || eyeEMagnitude < 0.0 || lines == null
                || lines.size() > MAX_LINES) {
            throw new IllegalArgumentException("invalid field vision payload");
        }
        lines = List.copyOf(lines);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(final ByteBuf buffer, final FieldVisionSamplesPayload payload) {
        buffer.writeDouble(payload.originX);
        buffer.writeDouble(payload.originY);
        buffer.writeDouble(payload.originZ);
        buffer.writeDouble(payload.eyeBMagnitude);
        buffer.writeDouble(payload.eyeEMagnitude);
        buffer.writeInt(payload.lines.size());
        for (final Line line : payload.lines) {
            buffer.writeByte(line.channel());
            buffer.writeInt(line.points().size());
            for (final Sample point : line.points()) {
                buffer.writeFloat(point.dx());
                buffer.writeFloat(point.dy());
                buffer.writeFloat(point.dz());
                buffer.writeFloat(point.strength());
            }
        }
    }

    private static FieldVisionSamplesPayload read(final ByteBuf buffer) {
        final double originX = buffer.readDouble();
        final double originY = buffer.readDouble();
        final double originZ = buffer.readDouble();
        final double eyeB = buffer.readDouble();
        final double eyeE = buffer.readDouble();
        final int lineCount = buffer.readInt();
        if (lineCount < 0 || lineCount > MAX_LINES) {
            throw new IllegalArgumentException("invalid field vision line count: " + lineCount);
        }
        final List<Line> lines = new ArrayList<>(lineCount);
        for (int i = 0; i < lineCount; i++) {
            final int channel = buffer.readUnsignedByte();
            final int count = buffer.readInt();
            if (count < 2 || count > MAX_POINTS_PER_LINE) {
                throw new IllegalArgumentException("invalid field vision point count: " + count);
            }
            final List<Sample> points = new ArrayList<>(count);
            for (int p = 0; p < count; p++) {
                points.add(new Sample(buffer.readFloat(), buffer.readFloat(),
                        buffer.readFloat(), buffer.readFloat()));
            }
            lines.add(new Line(channel, points));
        }
        return new FieldVisionSamplesPayload(originX, originY, originZ, eyeB, eyeE, lines);
    }
}
