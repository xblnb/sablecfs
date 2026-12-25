package dev.electromagnetic.sablecfs.fem;

public final class UniformMagneticFieldSource implements CurlFreeMagneticFieldSource {

    private final double hx;
    private final double hy;
    private final double hz;

    public UniformMagneticFieldSource(double hx, double hy, double hz) {
        this.hx = hx;
        this.hy = hy;
        this.hz = hz;
    }

    public static UniformMagneticFieldSource fromFluxDensity(double bx, double by, double bz) {
        return new UniformMagneticFieldSource(bx / EmConstants.MU_0, by / EmConstants.MU_0,
                bz / EmConstants.MU_0);
    }

    public double hx() {
        return hx;
    }

    public double hy() {
        return hy;
    }

    public double hz() {
        return hz;
    }

    @Override
    public void sampleH(double x, double y, double z, double[] out) {
        out[0] = hx;
        out[1] = hy;
        out[2] = hz;
    }

    @Override
    public double potentialAt(double x, double y, double z) {
        return -(hx * x + hy * y + hz * z);
    }
}
