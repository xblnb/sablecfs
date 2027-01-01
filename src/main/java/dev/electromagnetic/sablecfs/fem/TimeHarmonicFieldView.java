package dev.electromagnetic.sablecfs.fem;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Real instantaneous snapshot of a complex harmonic solution, at phase theta:
 * x(t) = Re(x_hat exp(j theta)). This adapts the frequency-domain solver to FieldSolution.
 */
public final class TimeHarmonicFieldView implements FieldSolution {
    private static final AtomicLong VERSION = new AtomicLong();

    private final TimeHarmonicAxisymmetricSolution harmonic;
    private final double phaseRadians;
    private final double cos;
    private final double sin;
    private final long version;

    public TimeHarmonicFieldView(final TimeHarmonicAxisymmetricSolution harmonic,
                                 final double phaseRadians) {
        if (harmonic == null) {
            throw new IllegalArgumentException("harmonic solution is required");
        }
        if (!Double.isFinite(phaseRadians)) {
            throw new IllegalArgumentException("phase must be finite");
        }
        this.harmonic = harmonic;
        this.phaseRadians = phaseRadians;
        this.cos = Math.cos(phaseRadians);
        this.sin = Math.sin(phaseRadians);
        this.version = VERSION.incrementAndGet();
    }

    public TimeHarmonicAxisymmetricSolution harmonic() {
        return harmonic;
    }

    public double phaseRadians() {
        return phaseRadians;
    }

    @Override
    public long version() {
        return version;
    }

    @Override
    public boolean covers(final double x, final double y, final double z) {
        return harmonic.covers(x, y, z);
    }

    @Override
    public void sampleB(final double x, final double y, final double z, final double[] out) {
        final Complex[] phasor = new Complex[3];
        harmonic.sampleB(x, y, z, phasor);
        realPart(phasor, out);
    }

    @Override
    public void sampleH(final double x, final double y, final double z, final double[] out) {
        final Complex[] phasor = new Complex[3];
        harmonic.sampleH(x, y, z, phasor);
        realPart(phasor, out);
    }

    @Override
    public void sampleE(final double x, final double y, final double z, final double[] out) {
        final Complex[] phasor = new Complex[3];
        harmonic.sampleE(x, y, z, phasor);
        realPart(phasor, out);
    }

    @Override
    public void sampleInducedE(final double x, final double y, final double z, final double[] out) {
        sampleE(x, y, z, out);
    }

    @Override
    public double energyJoules() {
        return harmonic.averageMagneticEnergyJoules();
    }

    @Override
    public double fluxThroughDisc(final double centreX, final double centreY, final double centreZ,
                                  final double normalX, final double normalY, final double normalZ,
                                  final double radius, final int turns) {
        if (!(radius > 0.0)) {
            return 0.0;
        }
        final double normalLength = Math.sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ);
        if (!(normalLength > 0.0)) {
            return 0.0;
        }
        final double nx = normalX / normalLength;
        final double ny = normalY / normalLength;
        final double nz = normalZ / normalLength;
        final double helperX = Math.abs(nx) < 0.9 ? 1.0 : 0.0;
        final double helperY = Math.abs(nx) < 0.9 ? 0.0 : 1.0;
        double ex = -nz * helperY;
        double ey = nz * helperX;
        double ez = nx * helperY - ny * helperX;
        final double basis = Math.sqrt(ex * ex + ey * ey + ez * ez);
        ex /= basis;
        ey /= basis;
        ez /= basis;
        final double fx = ny * ez - nz * ey;
        final double fy = nz * ex - nx * ez;
        final double fz = nx * ey - ny * ex;
        final double[] sample = new double[3];
        double total = 0.0;
        final int rings = 4;
        final int spokes = 12;
        for (int ring = 1; ring <= rings; ring++) {
            final double r = radius * ring / rings;
            final double weight = (2.0 * ring - 1.0) / (double) (rings * rings);
            final double area = Math.PI * radius * radius * weight;
            for (int spoke = 0; spoke < spokes; spoke++) {
                final double angle = 2.0 * Math.PI * spoke / spokes;
                final double c = Math.cos(angle);
                final double s = Math.sin(angle);
                sampleB(centreX + r * (c * ex + s * fx),
                        centreY + r * (c * ey + s * fy),
                        centreZ + r * (c * ez + s * fz), sample);
                total += (sample[0] * nx + sample[1] * ny + sample[2] * nz) * area / spokes;
            }
        }
        return total * turns;
    }

    private void realPart(final Complex[] phasor, final double[] out) {
        for (int i = 0; i < 3; i++) {
            out[i] = phasor[i].real() * cos - phasor[i].imaginary() * sin;
        }
    }
}
