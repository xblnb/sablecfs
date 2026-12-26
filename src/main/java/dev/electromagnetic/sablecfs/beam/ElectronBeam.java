package dev.electromagnetic.sablecfs.beam;

import java.util.ArrayList;
import java.util.List;

/** Non-relativistic electron trajectory in a uniform magnetic field. */
public final class ElectronBeam {
    public static final double ELEMENTARY_CHARGE = 1.602176634e-19;
    public static final double ELECTRON_MASS = 9.1093837015e-31;

    public record Point(double x, double y, double z) {
    }

    public record Trajectory(List<Point> points, double speedMetersPerSecond, double durationSeconds) {
        public Trajectory {
            points = List.copyOf(points);
        }
    }

    private ElectronBeam() {
    }

    public static double speedMetersPerSecond(final double accelerationVolts) {
        if (!(accelerationVolts >= 0.0) || !Double.isFinite(accelerationVolts)) {
            throw new IllegalArgumentException("acceleration voltage must be finite and non negative");
        }
        return Math.sqrt(2.0 * ELEMENTARY_CHARGE * accelerationVolts / ELECTRON_MASS);
    }

    /**
     * Samples an electron path in a uniform B field. B is in tesla, lengths in blocks/metres.
     * The path stops at maxPathLength, not at the first solid block.
     */
    public static Trajectory uniformField(final Point start,
                                          final double directionX,
                                          final double directionY,
                                          final double directionZ,
                                          final double accelerationVolts,
                                          final double bx,
                                          final double by,
                                          final double bz,
                                          final double maxPathLength,
                                          final int samples) {
        if (start == null || !finite(start.x(), start.y(), start.z())) {
            throw new IllegalArgumentException("start must be finite");
        }
        if (!(maxPathLength > 0.0) || !Double.isFinite(maxPathLength)) {
            throw new IllegalArgumentException("path length must be finite and positive");
        }
        if (samples < 2) {
            throw new IllegalArgumentException("at least two samples are required");
        }
        if (!finite(directionX, directionY, directionZ, bx, by, bz)) {
            throw new IllegalArgumentException("direction and magnetic field must be finite");
        }
        final double directionLength = Math.sqrt(directionX * directionX
                + directionY * directionY + directionZ * directionZ);
        if (!(directionLength > 0.0)) {
            throw new IllegalArgumentException("direction must not be zero");
        }

        final double speed = speedMetersPerSecond(accelerationVolts);
        final double dx = directionX / directionLength;
        final double dy = directionY / directionLength;
        final double dz = directionZ / directionLength;
        final double length = Math.sqrt(bx * bx + by * by + bz * bz);
        if (!(speed > 0.0) || length == 0.0) {
            final List<Point> points = new ArrayList<>(samples);
            for (int i = 0; i < samples; i++) {
                final double distance = maxPathLength * i / (samples - 1);
                points.add(new Point(
                        start.x() + dx * distance,
                        start.y() + dy * distance,
                        start.z() + dz * distance));
            }
            return new Trajectory(points, speed, speed > 0.0 ? maxPathLength / speed : 0.0);
        }

        final double nx = bx / length;
        final double ny = by / length;
        final double nz = bz / length;
        final double vx = dx * speed;
        final double vy = dy * speed;
        final double vz = dz * speed;
        final double parallel = vx * nx + vy * ny + vz * nz;
        final double perpX = vx - parallel * nx;
        final double perpY = vy - parallel * ny;
        final double perpZ = vz - parallel * nz;
        final double crossX = ny * perpZ - nz * perpY;
        final double crossY = nz * perpX - nx * perpZ;
        final double crossZ = nx * perpY - ny * perpX;
        final double omega = ELEMENTARY_CHARGE * length / ELECTRON_MASS;
        final double duration = maxPathLength / speed;
        final List<Point> points = new ArrayList<>(samples);
        for (int i = 0; i < samples; i++) {
            final double time = duration * i / (samples - 1);
            final double angle = omega * time;
            final double sin = Math.sin(angle);
            final double oneMinusCos = 1.0 - Math.cos(angle);
            final double along = parallel * time;
            points.add(new Point(
                    start.x() + nx * along + perpX * sin / omega + crossX * oneMinusCos / omega,
                    start.y() + ny * along + perpY * sin / omega + crossY * oneMinusCos / omega,
                    start.z() + nz * along + perpZ * sin / omega + crossZ * oneMinusCos / omega));
        }
        return new Trajectory(points, speed, duration);
    }

    private static boolean finite(final double... values) {
        for (final double value : values) {
            if (!Double.isFinite(value)) {
                return false;
            }
        }
        return true;
    }
}
