package dev.electromagnetic.sablecfs.field;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Pure field-line tracing used by the in-game field view; Sampler is supplied by a registry. */
public final class FieldLineTracer {
    private static final int SEEDS = 8;
    private static final int TRACE_STEPS = 16;
    private static final double SEED_RADIUS = 1.25;
    private static final double STEP_METRES = 0.38;
    private static final double REACH_METRES = 12.0;
    private static final double GOLDEN_ANGLE = 2.399963229728653;
    private static final double MIN_B_TESLA = 1.0e-9;
    private static final double MIN_E_VOLTS_PER_METRE = 1.0e-4;

    @FunctionalInterface
    public interface Sampler {
        /** Returns whether this point is covered by any field; out receives [x,y,z]. */
        boolean sample(int channel, double x, double y, double z, double[] out);
    }

    public record Point(double x, double y, double z, float strength) {
        public Point {
            if (!(Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z))
                    || !Float.isFinite(strength) || strength < 0.0F || strength > 1.0F) {
                throw new IllegalArgumentException("invalid traced point");
            }
        }
    }

    public record Line(int channel, List<Point> points) {
        public Line {
            if ((channel != 0 && channel != 1) || points == null || points.size() < 2
                    || points.size() > 64) {
                throw new IllegalArgumentException("invalid traced line");
            }
            points = List.copyOf(points);
        }
    }

    private record TracePoint(double x, double y, double z, double magnitude) {
    }

    private record Vector(double x, double y, double z) {
        private Vector add(final Vector other) {
            return new Vector(x + other.x, y + other.y, z + other.z);
        }

        private Vector subtract(final Vector other) {
            return new Vector(x - other.x, y - other.y, z - other.z);
        }

        private Vector scale(final double factor) {
            return new Vector(x * factor, y * factor, z * factor);
        }

        private double length() {
            return Math.sqrt(x * x + y * y + z * z);
        }
    }

    private FieldLineTracer() {
    }

    public static List<Line> traceChannel(final Sampler sampler, final int channel,
                                          final double originX, final double originY, final double originZ,
                                          final double focusX, final double focusY, final double focusZ) {
        if (channel < 0 || channel > 1) {
            throw new IllegalArgumentException("channel must be B (0) or E (1)");
        }
        final double minimum = channel == 0 ? MIN_B_TESLA : MIN_E_VOLTS_PER_METRE;
        final double[] scratch = new double[3];
        final List<Vector> seeds = new ArrayList<>(SEEDS);
        double maxSeed = 0.0;
        for (int i = 0; i < SEEDS; i++) {
            final double y = 1.0 - 2.0 * (i + 0.5) / SEEDS;
            final double ring = Math.sqrt(Math.max(0.0, 1.0 - y * y));
            final double angle = GOLDEN_ANGLE * i;
            final Vector seed = new Vector(
                    focusX + Math.cos(angle) * ring * SEED_RADIUS,
                    focusY + y * SEED_RADIUS,
                    focusZ + Math.sin(angle) * ring * SEED_RADIUS);
            seeds.add(seed);
            if (sample(sampler, channel, seed, scratch)) {
                maxSeed = Math.max(maxSeed, length(scratch));
            }
        }
        if (maxSeed < minimum) {
            return List.of();
        }
        final double floor = Math.max(minimum, maxSeed * 1.0e-4);
        final List<List<TracePoint>> raw = new ArrayList<>();
        double maxTrace = 0.0;
        for (final Vector seed : seeds) {
            if (!sample(sampler, channel, seed, scratch) || length(scratch) < floor) {
                continue;
            }
            final List<TracePoint> forward = trace(sampler, channel, originX, originY, originZ,
                    seed, 1.0, floor);
            final List<TracePoint> backward = trace(sampler, channel, originX, originY, originZ,
                    seed, -1.0, floor);
            if (forward.size() < 2 && backward.size() < 2) {
                continue;
            }
            Collections.reverse(backward);
            final List<TracePoint> merged = new ArrayList<>(backward);
            if (!forward.isEmpty()) {
                merged.addAll(forward.subList(1, forward.size()));
            }
            if (merged.size() < 2) {
                continue;
            }
            raw.add(merged);
            for (final TracePoint point : merged) {
                maxTrace = Math.max(maxTrace, point.magnitude());
            }
        }
        if (raw.isEmpty()) {
            return List.of();
        }
        final double strengthFloor = Math.max(minimum, maxTrace * 1.0e-4);
        final double logRange = Math.log(maxTrace / strengthFloor);
        final List<Line> lines = new ArrayList<>(raw.size());
        for (final List<TracePoint> points : raw) {
            final List<Point> samples = new ArrayList<>(points.size());
            for (final TracePoint point : points) {
                final float strength = logRange <= 1.0e-9 ? 0.5F : (float) clamp(
                        Math.log(Math.max(point.magnitude(), strengthFloor) / strengthFloor) / logRange,
                        0.0, 1.0);
                samples.add(new Point(point.x, point.y, point.z, strength));
            }
            if (samples.size() >= 2) {
                lines.add(new Line(channel, samples));
            }
        }
        return lines;
    }

    private static List<TracePoint> trace(final Sampler sampler, final int channel,
                                          final double originX, final double originY, final double originZ,
                                          final Vector seed, final double sign, final double floor) {
        final List<TracePoint> points = new ArrayList<>();
        final double[] scratch = new double[3];
        if (!sample(sampler, channel, seed, scratch)) {
            return points;
        }
        final double seedMagnitude = length(scratch);
        if (seedMagnitude < floor) {
            return points;
        }
        Vector position = seed;
        points.add(new TracePoint(position.x, position.y, position.z, seedMagnitude));
        for (int step = 0; step < TRACE_STEPS; step++) {
            final Vector k1 = unit(sampler, channel, position, scratch);
            if (k1 == null) {
                break;
            }
            final Vector k2 = unit(sampler, channel,
                    position.add(k1.scale(sign * 0.5 * STEP_METRES)), scratch);
            if (k2 == null) {
                break;
            }
            final Vector k3 = unit(sampler, channel,
                    position.add(k2.scale(sign * 0.5 * STEP_METRES)), scratch);
            if (k3 == null) {
                break;
            }
            final Vector k4 = unit(sampler, channel,
                    position.add(k3.scale(sign * STEP_METRES)), scratch);
            if (k4 == null) {
                break;
            }
            position = position.add(k1.scale(sign)
                    .add(k2.scale(sign * 2.0))
                    .add(k3.scale(sign * 2.0))
                    .add(k4.scale(sign))
                    .scale(STEP_METRES / 6.0));
            if (!sample(sampler, channel, position, scratch)) {
                break;
            }
            final double magnitude = length(scratch);
            final double dx = position.x - originX;
            final double dy = position.y - originY;
            final double dz = position.z - originZ;
            if (magnitude < floor || dx * dx + dy * dy + dz * dz > REACH_METRES * REACH_METRES) {
                break;
            }
            points.add(new TracePoint(position.x, position.y, position.z, magnitude));
        }
        return points;
    }

    private static Vector unit(final Sampler sampler, final int channel, final Vector position,
                               final double[] scratch) {
        if (!sample(sampler, channel, position, scratch)) {
            return null;
        }
        final double magnitude = length(scratch);
        if (!(magnitude > 0.0)) {
            return null;
        }
        return new Vector(scratch[0] / magnitude, scratch[1] / magnitude, scratch[2] / magnitude);
    }

    private static boolean sample(final Sampler sampler, final int channel,
                                  final Vector position, final double[] out) {
        return sampler.sample(channel, position.x, position.y, position.z, out);
    }

    private static double length(final double[] vector) {
        return Math.sqrt(vector[0] * vector[0] + vector[1] * vector[1] + vector[2] * vector[2]);
    }

    private static double clamp(final double value, final double low, final double high) {
        return Math.max(low, Math.min(high, value));
    }
}
