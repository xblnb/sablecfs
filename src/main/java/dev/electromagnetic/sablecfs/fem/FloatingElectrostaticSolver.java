package dev.electromagnetic.sablecfs.fem;

import java.util.List;

/**
 * Solves floating-conductor electrostatics using an affine charge response:
 * Q_i = Q_i0 + sum_j C_ij V_j. The small C system enforces the prescribed charges.
 */
public final class FloatingElectrostaticSolver {
    private final FloatingElectrostaticProblem problem;

    public FloatingElectrostaticSolver(final FloatingElectrostaticProblem problem) {
        this.problem = problem;
    }

    public FloatingElectrostaticSolution solve() {
        final int fixedCount = problem.fixedElectrodes().size();
        final int floatingCount = problem.floatingConductors().size();
        final double[] zero = new double[floatingCount];
        final ElectricPotentialSolution base = solveWithFloatingPotentials(zero);
        if (!base.converged()) {
            return new FloatingElectrostaticSolution(problem, base, zero, new double[floatingCount][floatingCount]);
        }
        final double[] q0 = new double[floatingCount];
        for (int i = 0; i < floatingCount; i++) {
            q0[i] = base.terminalCharge(fixedCount + i);
        }
        final double[][] capacitance = new double[floatingCount][floatingCount];
        for (int column = 0; column < floatingCount; column++) {
            final double[] trial = new double[floatingCount];
            trial[column] = 1.0;
            final ElectricPotentialSolution unit = solveWithFloatingPotentials(trial);
            if (!unit.converged()) {
                return new FloatingElectrostaticSolution(problem, unit, zero,
                        capacitance);
            }
            for (int row = 0; row < floatingCount; row++) {
                capacitance[row][column] = unit.terminalCharge(fixedCount + row) - q0[row];
            }
        }
        final double[] rhs = new double[floatingCount];
        for (int i = 0; i < floatingCount; i++) {
            rhs[i] = problem.floatingConductors().get(i).totalChargeCoulombs() - q0[i];
        }
        final double[] potentials = SmallDenseSolver.solve(capacitance, rhs);
        final ElectricPotentialSolution finalField = solveWithFloatingPotentials(potentials);
        return new FloatingElectrostaticSolution(problem, finalField, potentials, capacitance);
    }

    private ElectricPotentialSolution solveWithFloatingPotentials(final double[] potentials) {
        final ElectricPotentialProblem.Builder builder = ElectricPotentialProblem.builder()
                .grid(problem.grid())
                .permittivityLookup(problem.permittivity());
        if (problem.chargeDensity() != null) {
            builder.chargeDensity(problem.chargeDensity());
        }
        final List<FloatingElectrostaticProblem.FixedElectrode> fixed = problem.fixedElectrodes();
        for (final FloatingElectrostaticProblem.FixedElectrode electrode : fixed) {
            builder.terminal(electrode.name(), electrode.voltage(), electrode.region());
        }
        final List<FloatingElectrostaticProblem.FloatingConductor> floating = problem.floatingConductors();
        for (int i = 0; i < floating.size(); i++) {
            builder.terminal(floating.get(i).name(), potentials[i], floating.get(i).region());
        }
        return new ElectricPotentialSolver(builder.build()).solve();
    }
}
