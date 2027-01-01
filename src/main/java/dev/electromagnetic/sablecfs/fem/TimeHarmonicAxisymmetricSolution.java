package dev.electromagnetic.sablecfs.fem;

import java.util.Arrays;

/** Complex phasor solution for the axisymmetric A_phi eddy-current problem. */
public final class TimeHarmonicAxisymmetricSolution {
    private final AxisymmetricFieldProblem problem;
    private final double[] radial;
    private final double[] axial;
    private final double[] vectorPotentialReal;
    private final double[] vectorPotentialImag;
    private final double frequencyHz;
    private final double omega;
    private final double eddyLossWatts;
    private final double averageMagneticEnergyJoules;
    private final Complex complexPower;
    private final boolean converged;
    private final int iterations;
    private final double residual;

    TimeHarmonicAxisymmetricSolution(final AxisymmetricFieldProblem problem,
                                     final double[] radial, final double[] axial,
                                     final double[] vectorPotentialReal,
                                     final double[] vectorPotentialImag,
                                     final double frequencyHz, final double omega,
                                     final double eddyLossWatts,
                                     final double averageMagneticEnergyJoules,
                                     final Complex complexPower,
                                     final boolean converged, final int iterations,
                                     final double residual) {
        this.problem = problem;
        this.radial = radial.clone();
        this.axial = axial.clone();
        this.vectorPotentialReal = vectorPotentialReal;
        this.vectorPotentialImag = vectorPotentialImag;
        this.frequencyHz = frequencyHz;
        this.omega = omega;
        this.eddyLossWatts = eddyLossWatts;
        this.averageMagneticEnergyJoules = averageMagneticEnergyJoules;
        this.complexPower = complexPower;
        this.converged = converged;
        this.iterations = iterations;
        this.residual = residual;
    }

    public boolean converged() {
        return converged;
    }

    public int iterations() {
        return iterations;
    }

    public double residual() {
        return residual;
    }

    public double frequencyHz() {
        return frequencyHz;
    }

    public double omega() {
        return omega;
    }

    /** Time-averaged Joule loss in all conducting regions, for peak phasors. */
    public double eddyLossWatts() {
        return eddyLossWatts;
    }

    /** Time-averaged stored magnetic energy for peak phasors: (1/4) integral B.H dV. */
    public double averageMagneticEnergyJoules() {
        return averageMagneticEnergyJoules;
    }

    /** Complex power supplied by the excitation sheet currents, S = P + jQ. */
    public Complex complexPower() {
        return complexPower;
    }

    /**
     * Driving-point impedance 2S/I_peak^2 for a common peak current amplitude that scales all
     * excitation current sheets.
     */
    public Complex complexImpedance(final double peakCurrent) {
        if (!(Math.abs(peakCurrent) > 0.0) || !Double.isFinite(peakCurrent)) {
            throw new IllegalArgumentException("peak current must be finite and non zero");
        }
        return complexPower.scale(2.0 / (peakCurrent * peakCurrent));
    }

    public double[] radialGrid() {
        return radial.clone();
    }

    public double[] axialGrid() {
        return axial.clone();
    }

    public boolean covers(final double x, final double y, final double z) {
        return inDomain(localPoint(x, y, z));
    }

    private static final class LocalPoint {
        private final double rho;
        private final double z;
        private final double px;
        private final double py;
        private final double pz;

        private LocalPoint(final double rho, final double z,
                           final double px, final double py, final double pz) {
            this.rho = rho;
            this.z = z;
            this.px = px;
            this.py = py;
            this.pz = pz;
        }
    }

    private LocalPoint localPoint(final double x, final double y, final double z) {
        final double dx = x - problem.originX();
        final double dy = y - problem.originY();
        final double dz = z - problem.originZ();
        final double along = dx * problem.axisX() + dy * problem.axisY() + dz * problem.axisZ();
        final double px = dx - along * problem.axisX();
        final double py = dy - along * problem.axisY();
        final double pz = dz - along * problem.axisZ();
        return new LocalPoint(Math.sqrt(px * px + py * py + pz * pz), along, px, py, pz);
    }

    private boolean inDomain(final LocalPoint local) {
        return local.rho >= radial[0] - 1.0e-12 && local.rho <= radial[radial.length - 1] + 1.0e-12
                && local.z >= axial[0] - 1.0e-12 && local.z <= axial[axial.length - 1] + 1.0e-12;
    }

    private Complex node(final int i, final int j) {
        final int node = i * axial.length + j;
        return new Complex(vectorPotentialReal[node], vectorPotentialImag[node]);
    }

    private Complex valueAt(final LocalPoint local, final int i, final int j,
                            final double xi, final double eta) {
        final Complex a00 = node(i, j);
        final Complex a10 = node(i + 1, j);
        final Complex a11 = node(i + 1, j + 1);
        final Complex a01 = node(i, j + 1);
        return a00.scale((1.0 - xi) * (1.0 - eta))
                .add(a10.scale(xi * (1.0 - eta)))
                .add(a11.scale(xi * eta))
                .add(a01.scale((1.0 - xi) * eta));
    }

    private static int interval(final double[] grid, final double value) {
        if (value <= grid[0]) {
            return 0;
        }
        if (value >= grid[grid.length - 1]) {
            return grid.length - 2;
        }
        for (int i = 0; i < grid.length - 1; i++) {
            if (value <= grid[i + 1]) {
                return i;
            }
        }
        return grid.length - 2;
    }

    private Complex aPhi(final LocalPoint local, final int i, final int j,
                         final double xi, final double eta) {
        return valueAt(local, i, j, xi, eta);
    }

    public void sampleA(final double x, final double y, final double z, final Complex[] out) {
        final LocalPoint local = localPoint(x, y, z);
        if (!inDomain(local) || local.rho <= 1.0e-12) {
            setZero(out);
            return;
        }
        final int i = interval(radial, local.rho);
        final int j = interval(axial, local.z);
        final double xi = (local.rho - radial[i]) / (radial[i + 1] - radial[i]);
        final double eta = (local.z - axial[j]) / (axial[j + 1] - axial[j]);
        final Complex a = aPhi(local, i, j, xi, eta);
        final double ePhiX = problem.axisY() * local.pz - problem.axisZ() * local.py;
        final double ePhiY = problem.axisZ() * local.px - problem.axisX() * local.pz;
        final double ePhiZ = problem.axisX() * local.py - problem.axisY() * local.px;
        out[0] = a.scale(ePhiX / local.rho);
        out[1] = a.scale(ePhiY / local.rho);
        out[2] = a.scale(ePhiZ / local.rho);
    }

    public void sampleB(final double x, final double y, final double z, final Complex[] out) {
        final LocalPoint local = localPoint(x, y, z);
        if (!inDomain(local)) {
            setZero(out);
            return;
        }
        final int j = interval(axial, local.z);
        final double eta = (local.z - axial[j]) / (axial[j + 1] - axial[j]);
        Complex radialField;
        Complex axialField;
        if (local.rho <= 1.0e-12) {
            radialField = Complex.ZERO;
            final Complex a1 = node(1, j).scale(1.0 - eta).add(node(1, j + 1).scale(eta));
            axialField = a1.scale(2.0 / radial[1]);
        } else {
            final int i = interval(radial, local.rho);
            final double xi = (local.rho - radial[i]) / (radial[i + 1] - radial[i]);
            final Complex a00 = node(i, j);
            final Complex a10 = node(i + 1, j);
            final Complex a11 = node(i + 1, j + 1);
            final Complex a01 = node(i, j + 1);
            final Complex a = valueAt(local, i, j, xi, eta);
            final double dr = radial[i + 1] - radial[i];
            final double dz = axial[j + 1] - axial[j];
            final Complex dAdr = a10.subtract(a00).scale(1.0 - eta)
                    .add(a11.subtract(a01).scale(eta)).scale(1.0 / dr);
            final Complex dAdz = a01.subtract(a00).scale(1.0 - xi)
                    .add(a11.subtract(a10).scale(xi)).scale(1.0 / dz);
            radialField = dAdz.negate();
            axialField = a.scale(1.0 / local.rho).add(dAdr);
        }
        final double radialX = local.rho > 1.0e-12 ? local.px / local.rho : 0.0;
        final double radialY = local.rho > 1.0e-12 ? local.py / local.rho : 0.0;
        final double radialZ = local.rho > 1.0e-12 ? local.pz / local.rho : 0.0;
        out[0] = radialField.scale(radialX).add(axialField.scale(problem.axisX()));
        out[1] = radialField.scale(radialY).add(axialField.scale(problem.axisY()));
        out[2] = radialField.scale(radialZ).add(axialField.scale(problem.axisZ()));
    }

    public void sampleH(final double x, final double y, final double z, final Complex[] out) {
        sampleB(x, y, z, out);
        final LocalPoint local = localPoint(x, y, z);
        final double mu = EmConstants.MU_0 * problem.relativePermeability(local.rho, local.z);
        for (int i = 0; i < 3; i++) {
            out[i] = out[i].scale(1.0 / mu);
        }
    }

    /** Induced electric field E = -j omega A (Weyl gauge), as a complex phasor. */
    public void sampleE(final double x, final double y, final double z, final Complex[] aOut) {
        sampleA(x, y, z, aOut);
        for (int i = 0; i < 3; i++) {
            final Complex a = aOut[i];
            aOut[i] = new Complex(omega * a.imaginary(), -omega * a.real());
        }
    }

    public void sampleJEddy(final double x, final double y, final double z, final Complex[] out) {
        final LocalPoint local = localPoint(x, y, z);
        final double sigma = problem.conductivity(local.rho, local.z);
        sampleE(x, y, z, out);
        for (int i = 0; i < 3; i++) {
            out[i] = out[i].scale(sigma);
        }
    }

    private static void setZero(final Complex[] out) {
        Arrays.fill(out, Complex.ZERO);
    }
}
