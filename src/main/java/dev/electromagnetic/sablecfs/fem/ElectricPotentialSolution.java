package dev.electromagnetic.sablecfs.fem;

import java.util.Arrays;

public final class ElectricPotentialSolution {

    private final ElectricPotentialProblem problem;
    private final double[] potential;
    private final double[] electricField;
    private final double[] terminalCharges;
    private final double energyJoules;
    private final int iterations;
    private final double residual;
    private final boolean converged;

    ElectricPotentialSolution(final ElectricPotentialProblem problem,
                              final double[] potential,
                              final double[] electricField,
                              final double[] terminalCharges,
                              final double energyJoules,
                              final int iterations,
                              final double residual,
                              final boolean converged) {
        this.problem = problem;
        this.potential = potential;
        this.electricField = electricField;
        this.terminalCharges = terminalCharges;
        this.energyJoules = energyJoules;
        this.iterations = iterations;
        this.residual = residual;
        this.converged = converged;
    }

    public ElectricPotentialProblem problem() {
        return problem;
    }

    public VoxelGrid grid() {
        return problem.grid();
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

    public double potentialAtCell(final int cell) {
        return potential[cell];
    }

    public double potentialAtCell(final int i, final int j, final int k) {
        return potential[grid().index(i, j, k)];
    }

    public double potentialAt(final double x, final double y, final double z) {
        if (!grid().contains(x, y, z)) {
            return 0.0;
        }
        return interpolate(potential, 1, 0, x, y, z);
    }

    /** Electric field E = -grad(phi), sampled from cell-centred potentials. */
    public void sampleE(final double x, final double y, final double z, final double[] out) {
        if (!grid().contains(x, y, z)) {
            out[0] = 0.0;
            out[1] = 0.0;
            out[2] = 0.0;
            return;
        }
        out[0] = interpolate(electricField, 3, 0, x, y, z);
        out[1] = interpolate(electricField, 3, 1, x, y, z);
        out[2] = interpolate(electricField, 3, 2, x, y, z);
    }

    public double energyJoules() {
        return energyJoules;
    }

    public int terminalCount() {
        return problem.terminalCount();
    }

    public String terminalName(final int terminal) {
        return problem.terminalName(terminal);
    }

    public double terminalVoltage(final int terminal) {
        return problem.terminalVoltage(terminal);
    }

    public double terminalCharge(final int terminal) {
        return terminalCharges[terminal];
    }

    public double[] terminalCharges() {
        return Arrays.copyOf(terminalCharges, terminalCharges.length);
    }

    private double interpolate(final double[] values, final int stride, final int offset,
                               final double x, final double y, final double z) {
        final VoxelGrid grid = grid();
        final int i = grid.locateX(x);
        final int j = grid.locateY(y);
        final int k = grid.locateZ(z);
        final double tx = fraction(x, grid.centreX(i), grid.centreX(i + 1));
        final double ty = fraction(y, grid.centreY(j), grid.centreY(j + 1));
        final double tz = fraction(z, grid.centreZ(k), grid.centreZ(k + 1));

        final double c000 = value(values, stride, offset, i, j, k);
        final double c100 = value(values, stride, offset, i + 1, j, k);
        final double c010 = value(values, stride, offset, i, j + 1, k);
        final double c110 = value(values, stride, offset, i + 1, j + 1, k);
        final double c001 = value(values, stride, offset, i, j, k + 1);
        final double c101 = value(values, stride, offset, i + 1, j, k + 1);
        final double c011 = value(values, stride, offset, i, j + 1, k + 1);
        final double c111 = value(values, stride, offset, i + 1, j + 1, k + 1);
        final double c00 = c000 + (c100 - c000) * tx;
        final double c10 = c010 + (c110 - c010) * tx;
        final double c01 = c001 + (c101 - c001) * tx;
        final double c11 = c011 + (c111 - c011) * tx;
        final double c0 = c00 + (c10 - c00) * ty;
        final double c1 = c01 + (c11 - c01) * ty;
        return c0 + (c1 - c0) * tz;
    }

    private double value(final double[] values, final int stride, final int offset,
                         final int i, final int j, final int k) {
        return values[grid().index(i, j, k) * stride + offset];
    }

    private static double fraction(final double value, final double low, final double high) {
        final double fraction = (value - low) / (high - low);
        return fraction < 0.0 ? 0.0 : Math.min(fraction, 1.0);
    }
}
