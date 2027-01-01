package dev.electromagnetic.sablecfs.field;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class FieldLineTracerTest {
    private static FieldLineTracer.Sampler uniform(final double x, final double y, final double z) {
        return (channel, px, py, pz, out) -> {
            out[0] = x;
            out[1] = y;
            out[2] = z;
            return true;
        };
    }

    @Test
    void uniformMagneticFieldTracesOrderedLines() {
        final List<FieldLineTracer.Line> lines = FieldLineTracer.traceChannel(
                uniform(0.0, 0.0, 1.0), 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
        System.out.printf("PROBE field_trace magnetic_lines=%d first_points=%d last_point_count=%d%n",
                lines.size(), lines.isEmpty() ? 0 : lines.get(0).points().size(),
                lines.isEmpty() ? 0 : lines.get(lines.size() - 1).points().size());
        assertTrue(!lines.isEmpty() && lines.size() <= 16);
        for (final FieldLineTracer.Line line : lines) {
            assertTrue(line.channel() == 0 && line.points().size() >= 2);
            for (int i = 1; i < line.points().size(); i++) {
                final FieldLineTracer.Point previous = line.points().get(i - 1);
                final FieldLineTracer.Point point = line.points().get(i);
                assertTrue(point.z() > previous.z());
                assertTrue(point.strength() >= 0.0F && point.strength() <= 1.0F);
            }
        }
    }

    @Test
    void uniformElectricFieldUsesTheSecondChannelAndDirection() {
        final List<FieldLineTracer.Line> lines = FieldLineTracer.traceChannel(
                uniform(2.0, 0.0, 0.0), 1, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
        assertTrue(!lines.isEmpty());
        for (final FieldLineTracer.Line line : lines) {
            assertTrue(line.channel() == 1);
            for (int i = 1; i < line.points().size(); i++) {
                assertTrue(line.points().get(i).x() > line.points().get(i - 1).x());
            }
        }
    }

    @Test
    void zeroAndDisconnectedFieldsProduceNoLines() {
        assertTrue(FieldLineTracer.traceChannel(
                uniform(0.0, 0.0, 0.0), 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0).isEmpty());
        final FieldLineTracer.Sampler absent = (channel, x, y, z, out) -> false;
        assertTrue(FieldLineTracer.traceChannel(
                absent, 1, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0).isEmpty());
    }
}
