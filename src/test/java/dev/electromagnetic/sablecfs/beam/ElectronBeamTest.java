package dev.electromagnetic.sablecfs.beam;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
}
