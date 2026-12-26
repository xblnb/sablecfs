package dev.electromagnetic.sablecfs.fem;

import java.util.Arrays;
import java.util.Objects;

/** Linear, isotropic, static electric potential solver on a voxel grid. */
public final class ElectricPotentialSolver {
    public static final double DEFAULT_TOLERANCE = 1.0e-10;
    public static final int DEFAULT_MAX_ITERATIONS = 4000;

    private final ElectricPotentialProblem problem;
    private final VoxelGrid grid;
    private final int unknownCount;
    private final int[] unknownOfCell;
    private final int[] neighbourOfUnknown;
    private final double[] neighbourConductance;
    private final double[] diagonal;
    private final double[] rhs;
    private final double[] fixedConductance;

    public ElectricPotentialSolver(final ElectricPotentialProblem problem) {
        this.problem = Objects.requireNonNull(problem, "problem");
        this.grid = problem.grid();
        final int count = grid.cellCount();
        this.unknownOfCell = new int[count];
        Arrays.fill(unknownOfCell, -1);
        int unknowns = 0;
        for (int cell = 0; cell < count; cell++) {
            if (problem.terminalOfCell(cell) < 0) {
                unknownOfCell[cell] = unknowns++;
            } else if (problem.chargeDensity(cell) != 0.0) {
                throw new IllegalArgumentException("volume charge density on a terminal cell is unsupported");
            }
        }
        if (unknowns == 0) {
            throw new IllegalArgumentException("all grid cells are terminals; no potential unknowns");
        }
        this.unknownCount = unknowns;
        this.neighbourOfUnknown = new int[unknowns * 6];
        Arrays.fill(neighbourOfUnknown, -1);
        this.neighbourConductance = new double[unknowns * 6];
        this.diagonal = new double[unknowns];
        this.rhs = new double[unknowns];
        this.fixedConductance = new double[unknowns];

        for (int i = 0; i < grid.nx(); i++) {
            for (int j = 0; j < grid.ny(); j++) {
                for (int k = 0; k < grid.nz(); k++) {
                    final int cell = grid.index(i, j, k);
                    final int unknown = unknownOfCell[cell];
                    if (unknown < 0) {
                        continue;
                    }
                    if (i > 0) {
                        addFace(unknown, 0, grid.index(i - 1, j, k), xFace(i - 1, j, k));
                    }
                    if (i + 1 < grid.nx()) {
                        addFace(unknown, 1, grid.index(i + 1, j, k), xFace(i, j, k));
                    }
                    if (j > 0) {
                        addFace(unknown, 2, grid.index(i, j - 1, k), yFace(i, j - 1, k));
                    }
                    if (j + 1 < grid.ny()) {
                        addFace(unknown, 3, grid.index(i, j + 1, k), yFace(i, j, k));
                    }
                    if (k > 0) {
                        addFace(unknown, 4, grid.index(i, j, k - 1), zFace(i, j, k - 1));
                    }
                    if (k + 1 < grid.nz()) {
                        addFace(unknown, 5, grid.index(i, j, k + 1), zFace(i, j, k));
                    }
                    rhs[unknown] += problem.chargeDensity(cell) * grid.volume(i, j, k);
                }
            }
        }
        requireConnectedToTerminal();
    }

    private void addFace(final int unknown, final int slot, final int neighbourCell, final double g) {
        diagonal[unknown] += g;
        final int terminal = problem.terminalOfCell(neighbourCell);
        if (terminal >= 0) {
            rhs[unknown] += g * problem.terminalVoltage(terminal);
            fixedConductance[unknown] += g;
        } else {
            neighbourOfUnknown[unknown * 6 + slot] = unknownOfCell[neighbourCell];
            neighbourConductance[unknown * 6 + slot] = g;
        }
    }

    private void requireConnectedToTerminal() {
        final boolean[] seen = new boolean[unknownCount];
        final int[] queue = new int[unknownCount];
        for (int start = 0; start < unknownCount; start++) {
            if (seen[start]) {
                continue;
            }
            int head = 0;
            int tail = 0;
            queue[tail++] = start;
            seen[start] = true;
            boolean touchesTerminal = false;
            while (head < tail) {
                final int current = queue[head++];
                if (fixedConductance[current] > 0.0) {
                    touchesTerminal = true;
                }
                for (int slot = 0; slot < 6; slot++) {
                    final int next = neighbourOfUnknown[current * 6 + slot];
                    if (next >= 0 && !seen[next]) {
                        seen[next] = true;
                        queue[tail++] = next;
                    }
                }
            }
            if (!touchesTerminal) {
                throw new IllegalArgumentException(
                        "a connected part of the grid has no terminal; the potential is not uniquely defined");
            }
        }
    }

    public ElectricPotentialSolution solve() {
        return solve(DEFAULT_TOLERANCE, DEFAULT_MAX_ITERATIONS);
    }

    public ElectricPotentialSolution solve(final double tolerance, final int maxIterations) {
        if (!(tolerance > 0.0) || !Double.isFinite(tolerance)) {
            throw new IllegalArgumentException("tolerance must be finite and positive");
        }
        if (maxIterations <= 0) {
            throw new IllegalArgumentException("max iterations must be positive");
        }

        final double[] values = new double[unknownCount];
        final double[] residualVector = rhs.clone();
        final double[] preconditioned = new double[unknownCount];
        final double[] direction = new double[unknownCount];
        final double[] product = new double[unknownCount];
        final double normRhs = norm(rhs);
        double residualNorm = norm(residualVector);
        int iterations = 0;
        boolean converged = residualNorm <= tolerance * Math.max(normRhs, 1.0e-300);
        if (!converged) {
            precondition(residualVector, preconditioned);
            System.arraycopy(preconditioned, 0, direction, 0, unknownCount);
            double rz = dot(residualVector, preconditioned);
            while (iterations < maxIterations) {
                applyMatrix(direction, product);
                final double pAp = dot(direction, product);
                if (!(pAp > 0.0) || !Double.isFinite(pAp)) {
                    break;
                }
                final double alpha = rz / pAp;
                for (int u = 0; u < unknownCount; u++) {
                    values[u] += alpha * direction[u];
                    residualVector[u] -= alpha * product[u];
                }
                iterations++;
                residualNorm = norm(residualVector);
                if (residualNorm <= tolerance * Math.max(normRhs, 1.0e-300)) {
                    converged = true;
                    break;
                }
                precondition(residualVector, preconditioned);
                final double nextRz = dot(residualVector, preconditioned);
                if (!(nextRz > 0.0)) {
                    break;
                }
                final double beta = nextRz / rz;
                for (int u = 0; u < unknownCount; u++) {
                    direction[u] = preconditioned[u] + beta * direction[u];
                }
                rz = nextRz;
            }
        }

        final int count = grid.cellCount();
        final double[] potential = new double[count];
        for (int cell = 0; cell < count; cell++) {
            final int terminal = problem.terminalOfCell(cell);
            potential[cell] = terminal >= 0 ? problem.terminalVoltage(terminal) : values[unknownOfCell[cell]];
        }

        final double[] electricField = new double[count * 3];
        for (int i = 0; i < grid.nx(); i++) {
            for (int j = 0; j < grid.ny(); j++) {
                for (int k = 0; k < grid.nz(); k++) {
                    final int cell = grid.index(i, j, k);
                    electricField[cell * 3] = -gradientX(potential, i, j, k);
                    electricField[cell * 3 + 1] = -gradientY(potential, i, j, k);
                    electricField[cell * 3 + 2] = -gradientZ(potential, i, j, k);
                }
            }
        }

        final double[] terminalCharges = terminalCharges(potential);
        double energy = 0.0;
        for (int terminal = 0; terminal < problem.terminalCount(); terminal++) {
            energy += 0.5 * terminalCharges[terminal] * problem.terminalVoltage(terminal);
        }
        for (int cell = 0; cell < count; cell++) {
            if (problem.terminalOfCell(cell) < 0) {
                final int i = cell / (grid.ny() * grid.nz());
                final int j = (cell / grid.nz()) % grid.ny();
                final int k = cell % grid.nz();
                energy += 0.5 * problem.chargeDensity(cell) * potential[cell] * grid.volume(i, j, k);
            }
        }
        final double residual = normRhs == 0.0 ? residualNorm : residualNorm / normRhs;
        return new ElectricPotentialSolution(problem, potential, electricField, terminalCharges,
                energy, iterations, residual, converged);
    }

    private double[] terminalCharges(final double[] potential) {
        final double[] charges = new double[problem.terminalCount()];
        for (int i = 0; i < grid.nx(); i++) {
            for (int j = 0; j < grid.ny(); j++) {
                for (int k = 0; k < grid.nz(); k++) {
                    final int cell = grid.index(i, j, k);
                    final int terminal = problem.terminalOfCell(cell);
                    if (terminal < 0) {
                        continue;
                    }
                    final double phi = potential[cell];
                    if (i > 0) {
                        final int neighbour = grid.index(i - 1, j, k);
                        if (problem.terminalOfCell(neighbour) < 0) {
                            charges[terminal] += xFace(i - 1, j, k) * (phi - potential[neighbour]);
                        }
                    }
                    if (i + 1 < grid.nx()) {
                        final int neighbour = grid.index(i + 1, j, k);
                        if (problem.terminalOfCell(neighbour) < 0) {
                            charges[terminal] += xFace(i, j, k) * (phi - potential[neighbour]);
                        }
                    }
                    if (j > 0) {
                        final int neighbour = grid.index(i, j - 1, k);
                        if (problem.terminalOfCell(neighbour) < 0) {
                            charges[terminal] += yFace(i, j - 1, k) * (phi - potential[neighbour]);
                        }
                    }
                    if (j + 1 < grid.ny()) {
                        final int neighbour = grid.index(i, j + 1, k);
                        if (problem.terminalOfCell(neighbour) < 0) {
                            charges[terminal] += yFace(i, j, k) * (phi - potential[neighbour]);
                        }
                    }
                    if (k > 0) {
                        final int neighbour = grid.index(i, j, k - 1);
                        if (problem.terminalOfCell(neighbour) < 0) {
                            charges[terminal] += zFace(i, j, k - 1) * (phi - potential[neighbour]);
                        }
                    }
                    if (k + 1 < grid.nz()) {
                        final int neighbour = grid.index(i, j, k + 1);
                        if (problem.terminalOfCell(neighbour) < 0) {
                            charges[terminal] += zFace(i, j, k) * (phi - potential[neighbour]);
                        }
                    }
                }
            }
        }
        return charges;
    }

    private void applyMatrix(final double[] vector, final double[] out) {
        for (int u = 0; u < unknownCount; u++) {
            double sum = diagonal[u] * vector[u];
            final int base = u * 6;
            for (int slot = 0; slot < 6; slot++) {
                final int neighbour = neighbourOfUnknown[base + slot];
                if (neighbour >= 0) {
                    sum -= neighbourConductance[base + slot] * vector[neighbour];
                }
            }
            out[u] = sum;
        }
    }

    private void precondition(final double[] in, final double[] out) {
        for (int u = 0; u < unknownCount; u++) {
            out[u] = in[u] / diagonal[u];
        }
    }

    private double xFace(final int i, final int j, final int k) {
        final int a = grid.index(i, j, k);
        final int b = grid.index(i + 1, j, k);
        final double denominator = 0.5 * grid.widthX(i) / problem.relativePermittivity(a)
                + 0.5 * grid.widthX(i + 1) / problem.relativePermittivity(b);
        return EmConstants.EPSILON_0 * grid.widthY(j) * grid.widthZ(k) / denominator;
    }

    private double yFace(final int i, final int j, final int k) {
        final int a = grid.index(i, j, k);
        final int b = grid.index(i, j + 1, k);
        final double denominator = 0.5 * grid.widthY(j) / problem.relativePermittivity(a)
                + 0.5 * grid.widthY(j + 1) / problem.relativePermittivity(b);
        return EmConstants.EPSILON_0 * grid.widthX(i) * grid.widthZ(k) / denominator;
    }

    private double zFace(final int i, final int j, final int k) {
        final int a = grid.index(i, j, k);
        final int b = grid.index(i, j, k + 1);
        final double denominator = 0.5 * grid.widthZ(k) / problem.relativePermittivity(a)
                + 0.5 * grid.widthZ(k + 1) / problem.relativePermittivity(b);
        return EmConstants.EPSILON_0 * grid.widthX(i) * grid.widthY(j) / denominator;
    }

    private double gradientX(final double[] potential, final int i, final int j, final int k) {
        if (grid.nx() < 2) {
            return 0.0;
        }
        if (i == 0) {
            return (potential[grid.index(1, j, k)] - potential[grid.index(0, j, k)])
                    / (grid.centreX(1) - grid.centreX(0));
        }
        if (i == grid.nx() - 1) {
            return (potential[grid.index(i, j, k)] - potential[grid.index(i - 1, j, k)])
                    / (grid.centreX(i) - grid.centreX(i - 1));
        }
        return (potential[grid.index(i + 1, j, k)] - potential[grid.index(i - 1, j, k)])
                / (grid.centreX(i + 1) - grid.centreX(i - 1));
    }

    private double gradientY(final double[] potential, final int i, final int j, final int k) {
        if (grid.ny() < 2) {
            return 0.0;
        }
        if (j == 0) {
            return (potential[grid.index(i, 1, k)] - potential[grid.index(i, 0, k)])
                    / (grid.centreY(1) - grid.centreY(0));
        }
        if (j == grid.ny() - 1) {
            return (potential[grid.index(i, j, k)] - potential[grid.index(i, j - 1, k)])
                    / (grid.centreY(j) - grid.centreY(j - 1));
        }
        return (potential[grid.index(i, j + 1, k)] - potential[grid.index(i, j - 1, k)])
                / (grid.centreY(j + 1) - grid.centreY(j - 1));
    }

    private double gradientZ(final double[] potential, final int i, final int j, final int k) {
        if (grid.nz() < 2) {
            return 0.0;
        }
        if (k == 0) {
            return (potential[grid.index(i, j, 1)] - potential[grid.index(i, j, 0)])
                    / (grid.centreZ(1) - grid.centreZ(0));
        }
        if (k == grid.nz() - 1) {
            return (potential[grid.index(i, j, k)] - potential[grid.index(i, j, k - 1)])
                    / (grid.centreZ(k) - grid.centreZ(k - 1));
        }
        return (potential[grid.index(i, j, k + 1)] - potential[grid.index(i, j, k - 1)])
                / (grid.centreZ(k + 1) - grid.centreZ(k - 1));
    }

    private static double dot(final double[] a, final double[] b) {
        double sum = 0.0;
        for (int i = 0; i < a.length; i++) {
            sum += a[i] * b[i];
        }
        return sum;
    }

    private static double norm(final double[] values) {
        return Math.sqrt(dot(values, values));
    }
}
