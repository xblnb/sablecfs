package dev.electromagnetic.sablecfs.fem;

public interface FieldSolution {

    long version();

    void sampleB(double x, double y, double z, double[] out);

    void sampleH(double x, double y, double z, double[] out);

    void sampleE(double x, double y, double z, double[] out);

    double energyJoules();

    double fluxThroughDisc(double centreX, double centreY, double centreZ,
                           double normalX, double normalY, double normalZ,
                           double radius, int turns);

    default boolean covers(double x, double y, double z) {
        return true;
    }

    default void sampleInducedE(double x, double y, double z, double[] out) {
        out[0] = 0.0;
        out[1] = 0.0;
        out[2] = 0.0;
    }

    default void bodyForceAndTorque(double[] worldAabb, double[] centreOfMass,
                                    double[] outForce, double[] outTorque) {
        MaxwellStress.integrate(this, worldAabb, centreOfMass, outForce, outTorque);
    }
}
