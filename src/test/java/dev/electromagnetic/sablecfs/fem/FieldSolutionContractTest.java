package dev.electromagnetic.sablecfs.fem;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FieldSolutionContractTest {

    @Test
    void uniformFieldHasZeroNetForce() {
        FieldSolution uniform = new FieldSolution() {
            @Override
            public long version() {
                return 1L;
            }

            @Override
            public void sampleB(double x, double y, double z, double[] out) {
                out[0] = 0.0;
                out[1] = 0.0;
                out[2] = 0.25;
            }

            @Override
            public void sampleH(double x, double y, double z, double[] out) {
                out[0] = 0.0;
                out[1] = 0.0;
                out[2] = 0.25 / EmConstants.MU_0;
            }

            @Override
            public void sampleE(double x, double y, double z, double[] out) {
                out[0] = 0.0;
                out[1] = 0.0;
                out[2] = 0.0;
            }

            @Override
            public double energyJoules() {
                return 0.0;
            }

            @Override
            public double fluxThroughDisc(double centreX, double centreY, double centreZ,
                                          double normalX, double normalY, double normalZ,
                                          double radius, int turns) {
                return 0.0;
            }
        };
        double[] force = new double[3];
        double[] torque = new double[3];
        uniform.bodyForceAndTorque(
                new double[]{-1.0, -1.0, -1.0, 1.0, 1.0, 1.0},
                new double[]{0.0, 0.0, 0.0}, force, torque);
        for (int axis = 0; axis < 3; axis++) {
            assertEquals(0.0, force[axis], 1.0e-9);
            assertEquals(0.0, torque[axis], 1.0e-9);
        }
    }
}
