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

    @FunctionalInterface
    public interface FieldSampler {
        /** Magnetic flux density in tesla at a world point; out has length three. */
        void sampleB(double x, double y, double z, double[] out);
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

    /**
     * RK4 trajectory in a general static B field. The path parameter is arc length; the speed
     * stays constant because a static magnetic field does no work. Near fields with only a
     * single uniform sample this should agree with {@link #uniformField}.
     */
    public static Trajectory integrate(final FieldSampler field,
                                       final Point start,
                                       final double directionX,
                                       final double directionY,
                                       final double directionZ,
                                       final double accelerationVolts,
                                       final double maxPathLength,
                                       final int samples) {
        if (field == null || start == null || !finite(start.x(), start.y(), start.z())) {
            throw new IllegalArgumentException("field and finite start are required");
        }
        if (!(maxPathLength > 0.0) || !Double.isFinite(maxPathLength) || samples < 2) {
            throw new IllegalArgumentException("invalid path length or sample count");
        }
        if (!finite(directionX, directionY, directionZ)) {
            throw new IllegalArgumentException("direction must be finite");
        }
        final double directionLength = Math.sqrt(directionX * directionX
                + directionY * directionY + directionZ * directionZ);
        if (!(directionLength > 0.0)) {
            throw new IllegalArgumentException("direction must not be zero");
        }
        final double speed = speedMetersPerSecond(accelerationVolts);
        final double duration = speed > 0.0 ? maxPathLength / speed : 0.0;
        final double dt = duration / (samples - 1);
        double x = start.x();
        double y = start.y();
        double z = start.z();
        double vx = directionX / directionLength * speed;
        double vy = directionY / directionLength * speed;
        double vz = directionZ / directionLength * speed;
        final List<Point> points = new ArrayList<>(samples);
        points.add(new Point(x, y, z));
        final double qOverM = -ELEMENTARY_CHARGE / ELECTRON_MASS;
        final double[] b = new double[3];
        for (int sample = 1; sample < samples; sample++) {
            if (speed == 0.0) {
                points.add(new Point(x, y, z));
                continue;
            }
            final double[] k1 = derivative(vx, vy, vz, x, y, z, field, qOverM, b);
            final double[] k2 = derivative(vx + 0.5 * dt * k1[3], vy + 0.5 * dt * k1[4],
                    vz + 0.5 * dt * k1[5], x + 0.5 * dt * k1[0], y + 0.5 * dt * k1[1],
                    z + 0.5 * dt * k1[2], field, qOverM, b);
            final double[] k3 = derivative(vx + 0.5 * dt * k2[3], vy + 0.5 * dt * k2[4],
                    vz + 0.5 * dt * k2[5], x + 0.5 * dt * k2[0], y + 0.5 * dt * k2[1],
                    z + 0.5 * dt * k2[2], field, qOverM, b);
            final double[] k4 = derivative(vx + dt * k3[3], vy + dt * k3[4],
                    vz + dt * k3[5], x + dt * k3[0], y + dt * k3[1],
                    z + dt * k3[2], field, qOverM, b);
            x += dt / 6.0 * (k1[0] + 2.0 * k2[0] + 2.0 * k3[0] + k4[0]);
            y += dt / 6.0 * (k1[1] + 2.0 * k2[1] + 2.0 * k3[1] + k4[1]);
            z += dt / 6.0 * (k1[2] + 2.0 * k2[2] + 2.0 * k3[2] + k4[2]);
            vx += dt / 6.0 * (k1[3] + 2.0 * k2[3] + 2.0 * k3[3] + k4[3]);
            vy += dt / 6.0 * (k1[4] + 2.0 * k2[4] + 2.0 * k3[4] + k4[4]);
            vz += dt / 6.0 * (k1[5] + 2.0 * k2[5] + 2.0 * k3[5] + k4[5]);
            points.add(new Point(x, y, z));
        }
        return new Trajectory(points, speed, duration);
    }

    private static double[] derivative(final double vx, final double vy, final double vz,
                                       final double x, final double y, final double z,
                                       final FieldSampler field, final double qOverM,
                                       final double[] b) {
        field.sampleB(x, y, z, b);
        if (!finite(b[0], b[1], b[2])) {
            throw new IllegalArgumentException("field sampler returned a non finite B");
        }
        return new double[]{
                vx, vy, vz,
                qOverM * (vy * b[2] - vz * b[1]),
                qOverM * (vz * b[0] - vx * b[2]),
                qOverM * (vx * b[1] - vy * b[0])
        };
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
