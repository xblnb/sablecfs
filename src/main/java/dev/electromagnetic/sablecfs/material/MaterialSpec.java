package dev.electromagnetic.sablecfs.material;

public record MaterialSpec(
        double relativePermeability,
        double electricalConductivity,
        double relativePermittivity,
        double saturationTesla) {

    public static final MaterialSpec AIR = new MaterialSpec(1.0, 0.0, 1.0, 0.0);

    public MaterialSpec {
        if (!(relativePermeability >= 1.0) || !Double.isFinite(relativePermeability)) {
            throw new IllegalArgumentException("relative permeability must be finite and at least 1");
        }
        if (!(electricalConductivity >= 0.0) || !Double.isFinite(electricalConductivity)) {
            throw new IllegalArgumentException("electrical conductivity must be finite and non negative");
        }
        if (!(relativePermittivity >= 1.0) || !Double.isFinite(relativePermittivity)) {
            throw new IllegalArgumentException("relative permittivity must be finite and at least 1");
        }
        if (!(saturationTesla >= 0.0) || !Double.isFinite(saturationTesla)) {
            throw new IllegalArgumentException("saturation must be finite and non negative");
        }
    }
}
