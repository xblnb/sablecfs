package dev.electromagnetic.sablecfs.fem;

public final class EmConstants {

    public static final double MU_0 = 4.0E-7D * Math.PI;
    public static final double EPSILON_0 = 8.8541878128E-12D;
    public static final double COPPER_RESISTIVITY = 1.72E-8D;
    public static final double IRON_SATURATION_FLUX = 2.4D;
    public static final double NDFEB_REMANENCE = 1.3D;
    public static final double NDFEB_COERCIVITY = 8.9E5D;

    private EmConstants() {
    }

    public static double bFromH(double hAmperePerMetre, double muRelative) {
        return MU_0 * muRelative * hAmperePerMetre;
    }

    public static double solenoidFluxDensity(double turns, double current, double lengthMetres, double muRelative) {
        if (!(lengthMetres > 0.0)) {
            throw new IllegalArgumentException("length must be positive");
        }
        return MU_0 * muRelative * turns * current / lengthMetres;
    }
}
