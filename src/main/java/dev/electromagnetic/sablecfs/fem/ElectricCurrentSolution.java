package dev.electromagnetic.sablecfs.fem;

public final class ElectricCurrentSolution {
    private final ElectricCurrentProblem problem;
    private final double[] potential;
    private final double[] field;
    private final double[] currentDensity;
    private final double[] electrodeVoltages;
    private final double[] electrodeCurrents;
    private final double powerWatts;
    private final int iterations;
    private final double residual;
    private final boolean converged;

    ElectricCurrentSolution(final ElectricCurrentProblem problem, final double[] potential,
                            final double[] field, final double[] currentDensity,
                            final double[] electrodeVoltages, final double[] electrodeCurrents,
                            final double powerWatts, final int iterations, final double residual,
                            final boolean converged) {
        this.problem = problem;
        this.potential = potential;
        this.field = field;
        this.currentDensity = currentDensity;
        this.electrodeVoltages = electrodeVoltages;
        this.electrodeCurrents = electrodeCurrents;
        this.powerWatts = powerWatts;
        this.iterations = iterations;
        this.residual = residual;
        this.converged = converged;
    }

    public ElectricCurrentProblem problem() {
        return problem;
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

    public double powerWatts() {
        return powerWatts;
    }

    public double electrodeVoltage(final int electrode) {
        return electrodeVoltages[electrode];
    }

    public double electrodeCurrent(final int electrode) {
        return electrodeCurrents[electrode];
    }

    public double floatingVoltage(final int floating) {
        return electrodeVoltages[problem.fixedElectrodes().size() + floating];
    }

    public double floatingCurrent(final int floating) {
        return electrodeCurrents[problem.fixedElectrodes().size() + floating];
    }

    public double potentialAtCell(final int cell) {
        return potential[cell];
    }

    public double potentialAt(final double x, final double y, final double z) {
        final VoxelGrid grid = problem.grid();
        if (!grid.contains(x, y, z)) {
            return 0.0;
        }
        return interpolate(potential, 1, 0, x, y, z);
    }

    public void sampleE(final double x, final double y, final double z, final double[] out) {
        final VoxelGrid grid = problem.grid();
        if (!grid.contains(x, y, z)) {
            out[0] = 0.0;
            out[1] = 0.0;
            out[2] = 0.0;
            return;
        }
        out[0] = interpolate(field, 3, 0, x, y, z);
        out[1] = interpolate(field, 3, 1, x, y, z);
        out[2] = interpolate(field, 3, 2, x, y, z);
    }

    public void sampleJ(final double x, final double y, final double z, final double[] out) {
        final VoxelGrid grid = problem.grid();
        if (!grid.contains(x, y, z)) {
            out[0] = 0.0;
            out[1] = 0.0;
            out[2] = 0.0;
            return;
        }
        out[0] = interpolate(currentDensity, 3, 0, x, y, z);
        out[1] = interpolate(currentDensity, 3, 1, x, y, z);
        out[2] = interpolate(currentDensity, 3, 2, x, y, z);
    }

    public double resistanceOhms(final int highElectrode, final int lowElectrode) {
        final double voltage = electrodeVoltages[highElectrode] - electrodeVoltages[lowElectrode];
        final double current = electrodeCurrents[highElectrode];
        if (!(Math.abs(current) > 0.0)) {
            throw new ArithmeticException("zero terminal current");
        }
        return voltage / current;
    }

    private double interpolate(final double[] values, final int stride, final int offset,
                               final double x, final double y, final double z) {
        final VoxelGrid grid = problem.grid();
        final int i = grid.locateX(x);
        final int j = grid.locateY(y);
        final int k = grid.locateZ(z);
        final double tx = fraction(x, grid.centreX(i), grid.centreX(i + 1));
        final double ty = fraction(y, grid.centreY(j), grid.centreY(j + 1));
        final double tz = fraction(z, grid.centreZ(k), grid.centreZ(k + 1));
        double[] c = new double[8];
        int n = 0;
        for (int di = 0; di < 2; di++) {
            for (int dj = 0; dj < 2; dj++) {
                for (int dk = 0; dk < 2; dk++) {
                    c[n++] = value(values, stride, offset, i + di, j + dj, k + dk);
                }
            }
        }
        final double c00 = c[0] + (c[4] - c[0]) * tx;
        final double c10 = c[2] + (c[6] - c[2]) * tx;
        final double c01 = c[1] + (c[5] - c[1]) * tx;
        final double c11 = c[3] + (c[7] - c[3]) * tx;
        final double c0 = c00 + (c10 - c00) * ty;
        final double c1 = c01 + (c11 - c01) * ty;
        return c0 + (c1 - c0) * tz;
    }

    private double value(final double[] values, final int stride, final int offset,
                         final int i, final int j, final int k) {
        return values[problem.grid().index(i, j, k) * stride + offset];
    }

    private static double fraction(final double value, final double low, final double high) {
        final double fraction = (value - low) / (high - low);
        return fraction < 0.0 ? 0.0 : Math.min(fraction, 1.0);
    }
}
