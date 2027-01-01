package dev.electromagnetic.sablecfs.beam;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ElectronBeamTest {

    @Test
    void zeroFieldProducesAStraightPath() {
        final ElectronBeam.Trajectory path = ElectronBeam.uniformField(
                new ElectronBeam.Point(0.0, 0.0, 0.0),
                1.0, 0.0, 0.0,
                1000.0,
                0.0, 0.0, 0.0,
                2.0, 101);
        final ElectronBeam.Point end = path.points().get(path.points().size() - 1);
        assertEquals(2.0, end.x(), 1.0e-12);
        assertEquals(0.0, end.y(), 1.0e-12);
        assertEquals(0.0, end.z(), 1.0e-12);
        assertEquals(ElectronBeam.speedMetersPerSecond(1000.0), path.speedMetersPerSecond(), 1.0e-6);
    }

    @Test
    void perpendicularFieldCurvesAnElectronIntoARightHandArc() {
        final double volts = 1000.0;
        final double bx = 0.0;
        final double by = 0.0;
        final double bz = 2.0e-4;
        final double speed = ElectronBeam.speedMetersPerSecond(volts);
        final double omega = ElectronBeam.ELEMENTARY_CHARGE * bz / ElectronBeam.ELECTRON_MASS;
        final double radius = speed / omega;
        final ElectronBeam.Trajectory path = ElectronBeam.uniformField(
                new ElectronBeam.Point(0.0, 0.0, 0.0),
                1.0, 0.0, 0.0,
                volts, bx, by, bz,
                speed * (Math.PI * 0.5) / omega, 2);
        final ElectronBeam.Point end = path.points().get(path.points().size() - 1);
        assertEquals(radius, end.x(), radius * 1.0e-9);
        assertEquals(radius, end.y(), radius * 1.0e-9);
        assertEquals(0.0, end.z(), 1.0e-12);
    }

    @Test
    void fieldParallelToVelocityDoesNotDeflectTheBeam() {
        final ElectronBeam.Trajectory path = ElectronBeam.uniformField(
                new ElectronBeam.Point(1.0, 2.0, 3.0),
                0.0, 0.0, 1.0,
                1000.0,
                0.0, 0.0, 2.0e-4,
                1.5, 31);
        final ElectronBeam.Point end = path.points().get(path.points().size() - 1);
        assertEquals(1.0, end.x(), 1.0e-9);
        assertEquals(2.0, end.y(), 1.0e-9);
        assertEquals(4.5, end.z(), 1.0e-9);
    }

    @Test
    void rejectsInvalidTrajectoryParameters() {
        assertThrows(IllegalArgumentException.class,
                () -> ElectronBeam.speedMetersPerSecond(-1.0));
        assertThrows(IllegalArgumentException.class,
                () -> ElectronBeam.uniformField(new ElectronBeam.Point(0, 0, 0),
                        1.0, 0.0, 0.0, 1000.0, 0.0, 0.0, 0.0, 1.0, 1));
        assertThrows(IllegalArgumentException.class,
                () -> ElectronBeam.uniformField(new ElectronBeam.Point(0, 0, 0),
                        Double.NaN, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 2));
    }

    @Test
    void rk4IntegratorMatchesUniformAnalyticTrajectory() {
        final int samples = 2048;
        final double bz = 2.0e-4;
        final ElectronBeam.Point start = new ElectronBeam.Point(0.0, 0.0, 0.0);
        final ElectronBeam.Trajectory analytic = ElectronBeam.uniformField(
                start, 1.0, 0.0, 0.0, 1000.0, 0.0, 0.0, bz, 2.0, samples);
        final ElectronBeam.Trajectory numeric = ElectronBeam.integrate(
                (x, y, z, out) -> {
                    out[0] = 0.0;
                    out[1] = 0.0;
                    out[2] = bz;
                },
                start, 1.0, 0.0, 0.0, 1000.0, 2.0, samples);
        final ElectronBeam.Point expected = analytic.points().get(samples - 1);
        final ElectronBeam.Point actual = numeric.points().get(samples - 1);
        System.out.printf("PROBE beam_rk4 end=(%.12f,%.12f) analytic=(%.12f,%.12f)%n",
                actual.x(), actual.y(), expected.x(), expected.y());
        assertEquals(expected.x(), actual.x(), 1.0e-7);
        assertEquals(expected.y(), actual.y(), 1.0e-7);
        assertEquals(0.0, actual.z(), 1.0e-10);
    }

    @Test
    void rk4IntegratorSamplesASpatiallyVaryingField() {
        final ElectronBeam.FieldSampler field = (x, y, z, out) -> {
            out[0] = 0.0;
            out[1] = 0.0;
            out[2] = 2.0e-4 * (1.0 + 0.25 * x);
        };
        final ElectronBeam.Point start = new ElectronBeam.Point(0.0, 0.0, 0.0);
        final ElectronBeam.Trajectory coarse = ElectronBeam.integrate(
                field, start, 1.0, 0.0, 0.0, 1000.0, 1.0, 512);
        final ElectronBeam.Trajectory fine = ElectronBeam.integrate(
                field, start, 1.0, 0.0, 0.0, 1000.0, 1.0, 2048);
        final ElectronBeam.Point a = coarse.points().get(511);
        final ElectronBeam.Point b = fine.points().get(2047);
        System.out.printf("PROBE beam_nonuniform coarse=(%.9f,%.9f) fine=(%.9f,%.9f) delta=%.3e%n",
                a.x(), a.y(), b.x(), b.y(), Math.hypot(a.x() - b.x(), a.y() - b.y()));
        assertTrue(Double.isFinite(b.x()) && Double.isFinite(b.y()));
        assertTrue(b.y() > 0.0);
        assertTrue(Math.hypot(a.x() - b.x(), a.y() - b.y()) < 1.0e-4);
    }
}
