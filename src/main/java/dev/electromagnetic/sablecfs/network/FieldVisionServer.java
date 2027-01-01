package dev.electromagnetic.sablecfs.network;

import dev.electromagnetic.sablecfs.bridge.SableFieldRegistry;
import dev.electromagnetic.sablecfs.field.FieldLineTracer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Samples the actual registered solvers around the viewer's gaze and sends a bounded line set. */
public final class FieldVisionServer {
    private FieldVisionServer() {
    }

    public static FieldVisionSamplesPayload capture(final ServerPlayer player, final int mode) {
        final ServerLevel level = player.serverLevel();
        final Vec3 eye = player.getEyePosition();
        final Vec3 look = player.getLookAngle();
        // Snap the focus to a 2 m world grid: short camera turns do not regenerate every line.
        final Vec3 focus = new Vec3(
                Math.floor((eye.x + look.x * 4.0) / 2.0) * 2.0,
                Math.floor((eye.y + look.y * 4.0) / 2.0) * 2.0,
                Math.floor((eye.z + look.z * 4.0) / 2.0) * 2.0);
        final double[] scratch = new double[3];
        final double eyeB = sample(level, 0, eye.x, eye.y, eye.z, scratch) ? length(scratch) : 0.0;
        final double eyeE = sample(level, 1, eye.x, eye.y, eye.z, scratch) ? length(scratch) : 0.0;
        final List<FieldVisionSamplesPayload.Line> lines = new ArrayList<>();
        if ((mode & 1) != 0) {
            appendChannel(lines, level, 0, eye, focus);
        }
        if ((mode & 2) != 0) {
            appendChannel(lines, level, 1, eye, focus);
        }
        return new FieldVisionSamplesPayload(eye.x, eye.y, eye.z, eyeB, eyeE, lines);
    }

    private static void appendChannel(final List<FieldVisionSamplesPayload.Line> lines,
                                      final ServerLevel level, final int channel,
                                      final Vec3 origin, final Vec3 focus) {
        final FieldLineTracer.Sampler sampler = (selected, x, y, z, out) ->
                sample(level, selected, x, y, z, out);
        final List<FieldLineTracer.Line> traced = FieldLineTracer.traceChannel(
                sampler, channel, origin.x, origin.y, origin.z, focus.x, focus.y, focus.z);
        for (final FieldLineTracer.Line line : traced) {
            final List<FieldVisionSamplesPayload.Sample> samples = new ArrayList<>(line.points().size());
            for (final FieldLineTracer.Point point : line.points()) {
                samples.add(new FieldVisionSamplesPayload.Sample(
                        (float) (point.x() - origin.x),
                        (float) (point.y() - origin.y),
                        (float) (point.z() - origin.z), point.strength()));
            }
            lines.add(new FieldVisionSamplesPayload.Line(line.channel(), samples));
        }
    }

    private static boolean sample(final ServerLevel level, final int channel,
                                  final double x, final double y, final double z,
                                  final double[] out) {
        return channel == 0
                ? SableFieldRegistry.sampleWorldB(level, x, y, z, out)
                : SableFieldRegistry.sampleWorldE(level, x, y, z, out);
    }

    private static double length(final double[] vector) {
        return Math.sqrt(vector[0] * vector[0] + vector[1] * vector[1] + vector[2] * vector[2]);
    }
}
