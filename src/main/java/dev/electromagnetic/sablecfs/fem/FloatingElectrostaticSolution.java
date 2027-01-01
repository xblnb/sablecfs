package dev.electromagnetic.sablecfs.fem;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** Solution of an electrostatic problem with charge-constrained floating conductors. */
public final class FloatingElectrostaticSolution {
    private final FloatingElectrostaticProblem problem;
    private final ElectricPotentialSolution field;
    private final double[] floatingVoltages;
    private final double[][] capacitanceMatrix;
    private final double[] finalFloatingCharges;

    FloatingElectrostaticSolution(final FloatingElectrostaticProblem problem,
                                  final ElectricPotentialSolution field,
                                  final double[] floatingVoltages,
                                  final double[][] capacitanceMatrix) {
        this.problem = problem;
        this.field = field;
        this.floatingVoltages = floatingVoltages.clone();
        this.capacitanceMatrix = copy(capacitanceMatrix);
        this.finalFloatingCharges = new double[floatingVoltages.length];
        final int offset = problem.fixedElectrodes().size();
        for (int i = 0; i < finalFloatingCharges.length; i++) {
            finalFloatingCharges[i] = field.terminalCharge(offset + i);
        }
    }

    public FloatingElectrostaticProblem problem() {
        return problem;
    }

    public ElectricPotentialSolution field() {
        return field;
    }

    public boolean converged() {
        return field.converged();
    }

    public double potentialAt(final double x, final double y, final double z) {
        return field.potentialAt(x, y, z);
    }

    public double energyJoules() {
        return field.energyJoules();
    }

    public double floatingVoltage(final int index) {
        return floatingVoltages[index];
    }

    public double[] floatingVoltages() {
        return floatingVoltages.clone();
    }

    public double floatingCharge(final int index) {
        return finalFloatingCharges[index];
    }

    /** dQ_i/dV_j with all other floating potentials held fixed. */
    public double capacitanceEntry(final int row, final int column) {
        return capacitanceMatrix[row][column];
    }

    public double[][] capacitanceMatrix() {
        return copy(capacitanceMatrix);
    }

    public Map<String, Double> floatingVoltagesByName() {
        final Map<String, Double> result = new LinkedHashMap<>();
        for (int i = 0; i < floatingVoltages.length; i++) {
            result.put(problem.floatingConductors().get(i).name(), floatingVoltages[i]);
        }
        return result;
    }

    private static double[][] copy(final double[][] source) {
        final double[][] result = new double[source.length][];
        for (int i = 0; i < source.length; i++) {
            result[i] = Arrays.copyOf(source[i], source[i].length);
        }
        return result;
    }
}
