package dev.electromagnetic.sablecfs.fem;

import java.util.Arrays;

/**
 * Static conduction solver using a cell-centred finite-volume discretisation.
 * Floating electrodes are equipotential regions whose net injected current is constrained.
 */
public final class ElectricCurrentSolver {
    public static final double DEFAULT_TOLERANCE = 1.0e-10;
    public static final int DEFAULT_MAX_ITERATIONS = 10000;

    private final ElectricCurrentProblem problem;

    public ElectricCurrentSolver(final ElectricCurrentProblem problem) {
        this.problem = problem;
    }

    public ElectricCurrentSolution solve() {
        final int fixedCount = problem.fixedElectrodes().size();
        final int floatingCount = problem.floatingElectrodes().size();
        if (floatingCount == 0) {
            final DirichletResult result = solveDirichlet(new double[0]);
            return toSolution(result, new double[0]);
        }
        final DirichletResult base = solveDirichlet(new double[floatingCount]);
        final double[] offset = new double[floatingCount];
        for (int i = 0; i < floatingCount; i++) {
            offset[i] = base.currents()[fixedCount + i];
        }
        final double[][] conductance = new double[floatingCount][floatingCount];
        for (int column = 0; column < floatingCount; column++) {
            final double[] trial = new double[floatingCount];
            trial[column] = 1.0;
            final DirichletResult unit = solveDirichlet(trial);
            for (int row = 0; row < floatingCount; row++) {
                conductance[row][column] = unit.currents()[fixedCount + row] - offset[row];
            }
        }
        final double[] rhs = new double[floatingCount];
        for (int i = 0; i < floatingCount; i++) {
            rhs[i] = problem.floatingElectrodes().get(i).netCurrentAmperes() - offset[i];
        }
        final double[] floatingVoltages = SmallDenseSolver.solve(conductance, rhs);
        final DirichletResult solution = solveDirichlet(floatingVoltages);
        return toSolution(solution, floatingVoltages);
    }

    private ElectricCurrentSolution toSolution(final DirichletResult result, final double[] floatingVoltages) {
        return new ElectricCurrentSolution(problem, result.potential(), result.field(),
                result.currentDensity(), result.voltages(), result.currents(), result.power(),
                result.iterations(), result.residual(), result.converged());
    }

    private DirichletResult solveDirichlet(final double[] floatingVoltages) {
        final VoxelGrid grid = problem.grid();
        final int nx = grid.nx();
        final int ny = grid.ny();
        final int nz = grid.nz();
        final int cellCount = grid.cellCount();
        final int fixedCount = problem.fixedElectrodes().size();
        final int floatingCount = problem.floatingElectrodes().size();
        final int electrodeCount = fixedCount + floatingCount;
        final double[] electrodeVoltages = new double[electrodeCount];
        final int[] electrodeOfCell = new int[cellCount];
        Arrays.fill(electrodeOfCell, -1);
        for (int e = 0; e < electrodeCount; e++) {
            final ElectricCurrentProblem.Region region;
            if (e < fixedCount) {
                electrodeVoltages[e] = problem.fixedElectrodes().get(e).voltage();
                region = problem.fixedElectrodes().get(e).region();
            } else {
                electrodeVoltages[e] = floatingVoltages[e - fixedCount];
                region = problem.floatingElectrodes().get(e - fixedCount).region();
            }
            for (int i = 0; i < nx; i++) {
                for (int j = 0; j < ny; j++) {
                    for (int k = 0; k < nz; k++) {
                        if (!region.contains(i, j, k)) {
                            continue;
                        }
                        final int cell = grid.index(i, j, k);
                        if (electrodeOfCell[cell] >= 0) {
                            throw new IllegalArgumentException("electrode regions overlap at cell " + cell);
                        }
                        electrodeOfCell[cell] = e;
                    }
                }
            }
        }
        for (int e = 0; e < electrodeCount; e++) {
            boolean covers = false;
            for (int cell = 0; cell < cellCount; cell++) {
                if (electrodeOfCell[cell] == e) {
                    covers = true;
                    break;
                }
            }
            if (!covers) {
                throw new IllegalArgumentException("electrode covers no cells: " + e);
            }
        }

        final double[] sigma = new double[cellCount];
        for (int cell = 0; cell < cellCount; cell++) {
            sigma[cell] = problem.conductivityAtCell(cell);
        }
        final int[] unknownOfCell = new int[cellCount];
        Arrays.fill(unknownOfCell, -1);
        final boolean[] visited = new boolean[cellCount];
        final int[] queue = new int[cellCount];
        final int[] component = new int[cellCount];
        int unknownCount = 0;
        for (int start = 0; start < cellCount; start++) {
            if (visited[start] || electrodeOfCell[start] >= 0 || !(sigma[start] > 0.0)) {
                continue;
            }
            int head = 0;
            int tail = 0;
            int componentSize = 0;
            boolean touchesElectrode = false;
            queue[tail++] = start;
            visited[start] = true;
            while (head < tail) {
                final int cell = queue[head++];
                component[componentSize++] = cell;
                final int i = cellI(grid, cell);
                final int j = cellJ(grid, cell);
                final int k = cellK(grid, cell);
                for (int dir = 0; dir < 6; dir++) {
                    final int ii = i + (dir == 1 ? 1 : dir == 0 ? -1 : 0);
                    final int jj = j + (dir == 3 ? 1 : dir == 2 ? -1 : 0);
                    final int kk = k + (dir == 5 ? 1 : dir == 4 ? -1 : 0);
                    if (ii < 0 || ii >= nx || jj < 0 || jj >= ny || kk < 0 || kk >= nz) {
                        continue;
                    }
                    final int other = grid.index(ii, jj, kk);
                    if (!(sigma[other] > 0.0)) {
                        continue;
                    }
                    if (electrodeOfCell[other] >= 0) {
                        touchesElectrode = true;
                    } else if (!visited[other]) {
                        visited[other] = true;
                        queue[tail++] = other;
                    }
                }
            }
            if (!touchesElectrode) {
                continue;
            }
            for (int c = 0; c < componentSize; c++) {
                unknownOfCell[component[c]] = unknownCount++;
            }
        }

        final double[] diagonal = new double[unknownCount];
        final double[] rhs = new double[unknownCount];
        final int[] neighbour = new int[unknownCount * 6];
        final double[] coupling = new double[unknownCount * 6];
        Arrays.fill(neighbour, -1);
        for (int i = 0; i < nx; i++) {
            for (int j = 0; j < ny; j++) {
                for (int k = 0; k < nz; k++) {
                    final int cell = grid.index(i, j, k);
                    final int unknown = unknownOfCell[cell];
                    if (unknown < 0) {
                        continue;
                    }
                    final int[] di = {-1, 1, 0, 0, 0, 0};
                    final int[] dj = {0, 0, -1, 1, 0, 0};
                    final int[] dk = {0, 0, 0, 0, -1, 1};
                    for (int dir = 0; dir < 6; dir++) {
                        final int ii = i + di[dir];
                        final int jj = j + dj[dir];
                        final int kk = k + dk[dir];
                        if (ii < 0 || ii >= nx || jj < 0 || jj >= ny || kk < 0 || kk >= nz) {
                            continue;
                        }
                        final int other = grid.index(ii, jj, kk);
                        final double g = faceConductance(grid, sigma, cell, other);
                        if (!(g > 0.0)) {
                            continue;
                        }
                        diagonal[unknown] += g;
                        if (electrodeOfCell[other] >= 0) {
                            rhs[unknown] += g * electrodeVoltages[electrodeOfCell[other]];
                        } else {
                            final int otherUnknown = unknownOfCell[other];
                            if (otherUnknown >= 0) {
                                neighbour[unknown * 6 + dir] = otherUnknown;
                                coupling[unknown * 6 + dir] = g;
                            }
                        }
                    }
                }
            }
        }

        final double[] unknownPotential = new double[unknownCount];
        int iterations = 0;
        double residual = 0.0;
        boolean converged = true;
        double rhsNorm = 0.0;
        for (double value : rhs) {
            rhsNorm += value * value;
        }
        rhsNorm = Math.sqrt(rhsNorm);
        if (unknownCount > 0 && rhsNorm > 0.0) {
            double[] r = rhs.clone();
            double[] z = new double[unknownCount];
            double[] p = new double[unknownCount];
            double[] ap = new double[unknownCount];
            for (int i = 0; i < unknownCount; i++) {
                z[i] = r[i] / diagonal[i];
                p[i] = z[i];
            }
            double rz = dot(r, z);
            for (iterations = 1; iterations <= DEFAULT_MAX_ITERATIONS; iterations++) {
                multiplyCurrent(unknownCount, neighbour, coupling, diagonal, p, ap);
                final double pap = dot(p, ap);
                if (!(pap > 0.0) || !Double.isFinite(pap)) {
                    converged = false;
                    break;
                }
                final double alpha = rz / pap;
                for (int i = 0; i < unknownCount; i++) {
                    unknownPotential[i] += alpha * p[i];
                    r[i] -= alpha * ap[i];
                }
                residual = Math.sqrt(dot(r, r)) / rhsNorm;
                if (residual <= DEFAULT_TOLERANCE) {
                    break;
                }
                for (int i = 0; i < unknownCount; i++) {
                    z[i] = r[i] / diagonal[i];
                }
                final double rzNext = dot(r, z);
                final double beta = rzNext / rz;
                rz = rzNext;
                for (int i = 0; i < unknownCount; i++) {
                    p[i] = z[i] + beta * p[i];
                }
                if (iterations == DEFAULT_MAX_ITERATIONS) {
                    converged = false;
                }
            }
            converged = residual <= DEFAULT_TOLERANCE;
            if (rhsNorm == 0.0) {
                converged = true;
            }
        } else {
            converged = true;
        }

        final double[] potential = new double[cellCount];
        for (int i = 0; i < nx; i++) {
            for (int j = 0; j < ny; j++) {
                for (int k = 0; k < nz; k++) {
                    final int cell = grid.index(i, j, k);
                    if (electrodeOfCell[cell] >= 0) {
                        potential[cell] = electrodeVoltages[electrodeOfCell[cell]];
                    } else if (unknownOfCell[cell] >= 0) {
                        potential[cell] = unknownPotential[unknownOfCell[cell]];
                    }
                }
            }
        }
        final double[] field = new double[cellCount * 3];
        final double[] current = new double[cellCount * 3];
        for (int i = 0; i < nx; i++) {
            for (int j = 0; j < ny; j++) {
                for (int k = 0; k < nz; k++) {
                    final int cell = grid.index(i, j, k);
                    final double ex = -gradientX(grid, potential, i, j, k);
                    final double ey = -gradientY(grid, potential, i, j, k);
                    final double ez = -gradientZ(grid, potential, i, j, k);
                    field[cell * 3] = ex;
                    field[cell * 3 + 1] = ey;
                    field[cell * 3 + 2] = ez;
                    current[cell * 3] = sigma[cell] * ex;
                    current[cell * 3 + 1] = sigma[cell] * ey;
                    current[cell * 3 + 2] = sigma[cell] * ez;
                }
            }
        }

        final double[] electrodeCurrents = new double[electrodeCount];
        for (int i = 0; i < nx; i++) {
            for (int j = 0; j < ny; j++) {
                for (int k = 0; k < nz; k++) {
                    final int cell = grid.index(i, j, k);
                    final int electrode = electrodeOfCell[cell];
                    if (electrode < 0) {
                        continue;
                    }
                    final int[] di = {-1, 1, 0, 0, 0, 0};
                    final int[] dj = {0, 0, -1, 1, 0, 0};
                    final int[] dk = {0, 0, 0, 0, -1, 1};
                    for (int dir = 0; dir < 6; dir++) {
                        final int ii = i + di[dir];
                        final int jj = j + dj[dir];
                        final int kk = k + dk[dir];
                        if (ii < 0 || ii >= nx || jj < 0 || jj >= ny || kk < 0 || kk >= nz) {
                            continue;
                        }
                        final int other = grid.index(ii, jj, kk);
                        final double g = faceConductance(grid, sigma, cell, other);
                        if (g > 0.0) {
                            electrodeCurrents[electrode] += g
                                    * (electrodeVoltages[electrode] - potential[other]);
                        }
                    }
                }
            }
        }
        double power = 0.0;
        for (int i = 0; i < nx; i++) {
            for (int j = 0; j < ny; j++) {
                for (int k = 0; k < nz; k++) {
                    final int cell = grid.index(i, j, k);
                    if (i + 1 < nx) {
                        final double g = faceConductance(grid, sigma, cell, grid.index(i + 1, j, k));
                        power += g * square(potential[cell] - potential[grid.index(i + 1, j, k)]);
                    }
                    if (j + 1 < ny) {
                        final double g = faceConductance(grid, sigma, cell, grid.index(i, j + 1, k));
                        power += g * square(potential[cell] - potential[grid.index(i, j + 1, k)]);
                    }
                    if (k + 1 < nz) {
                        final double g = faceConductance(grid, sigma, cell, grid.index(i, j, k + 1));
                        power += g * square(potential[cell] - potential[grid.index(i, j, k + 1)]);
                    }
                }
            }
        }
        return new DirichletResult(potential, field, current, electrodeVoltages, electrodeCurrents,
                power, iterations, residual, converged);
    }

    private static void multiplyCurrent(final int n, final int[] neighbour, final double[] coupling,
                                        final double[] diagonal, final double[] vector, final double[] out) {
        for (int row = 0; row < n; row++) {
            double sum = diagonal[row] * vector[row];
            for (int dir = 0; dir < 6; dir++) {
                final int other = neighbour[row * 6 + dir];
                if (other >= 0) {
                    sum -= coupling[row * 6 + dir] * vector[other];
                }
            }
            out[row] = sum;
        }
    }

    private static double dot(final double[] a, final double[] b) {
        double sum = 0.0;
        for (int i = 0; i < a.length; i++) {
            sum += a[i] * b[i];
        }
        return sum;
    }

    private static double square(final double value) {
        return value * value;
    }

    private static double faceConductance(final VoxelGrid grid, final double[] sigma,
                                          final int a, final int b) {
        final int ia = cellI(grid, a);
        final int ja = cellJ(grid, a);
        final int ka = cellK(grid, a);
        final int ib = cellI(grid, b);
        final int jb = cellJ(grid, b);
        final int kb = cellK(grid, b);
        final double sa = sigma[a];
        final double sb = sigma[b];
        if (!(sa > 0.0) || !(sb > 0.0)) {
            return 0.0;
        }
        if (ia != ib) {
            return grid.widthY(ja) * grid.widthZ(ka)
                    / (0.5 * grid.widthX(ia) / sa + 0.5 * grid.widthX(ib) / sb);
        }
        if (ja != jb) {
            return grid.widthX(ia) * grid.widthZ(ka)
                    / (0.5 * grid.widthY(ja) / sa + 0.5 * grid.widthY(jb) / sb);
        }
        return grid.widthX(ia) * grid.widthY(ja)
                / (0.5 * grid.widthZ(ka) / sa + 0.5 * grid.widthZ(kb) / sb);
    }

    private static double gradientX(final VoxelGrid grid, final double[] phi, final int i, final int j, final int k) {
        if (grid.nx() < 2) {
            return 0.0;
        }
        if (i == 0) {
            return (phi[grid.index(1, j, k)] - phi[grid.index(0, j, k)])
                    / (grid.centreX(1) - grid.centreX(0));
        }
        if (i == grid.nx() - 1) {
            return (phi[grid.index(i, j, k)] - phi[grid.index(i - 1, j, k)])
                    / (grid.centreX(i) - grid.centreX(i - 1));
        }
        return (phi[grid.index(i + 1, j, k)] - phi[grid.index(i - 1, j, k)])
                / (grid.centreX(i + 1) - grid.centreX(i - 1));
    }

    private static double gradientY(final VoxelGrid grid, final double[] phi, final int i, final int j, final int k) {
        if (grid.ny() < 2) {
            return 0.0;
        }
        if (j == 0) {
            return (phi[grid.index(i, 1, k)] - phi[grid.index(i, 0, k)])
                    / (grid.centreY(1) - grid.centreY(0));
        }
        if (j == grid.ny() - 1) {
            return (phi[grid.index(i, j, k)] - phi[grid.index(i, j - 1, k)])
                    / (grid.centreY(j) - grid.centreY(j - 1));
        }
        return (phi[grid.index(i, j + 1, k)] - phi[grid.index(i, j - 1, k)])
                / (grid.centreY(j + 1) - grid.centreY(j - 1));
    }

    private static double gradientZ(final VoxelGrid grid, final double[] phi, final int i, final int j, final int k) {
        if (grid.nz() < 2) {
            return 0.0;
        }
        if (k == 0) {
            return (phi[grid.index(i, j, 1)] - phi[grid.index(i, j, 0)])
                    / (grid.centreZ(1) - grid.centreZ(0));
        }
        if (k == grid.nz() - 1) {
            return (phi[grid.index(i, j, k)] - phi[grid.index(i, j, k - 1)])
                    / (grid.centreZ(k) - grid.centreZ(k - 1));
        }
        return (phi[grid.index(i, j, k + 1)] - phi[grid.index(i, j, k - 1)])
                / (grid.centreZ(k + 1) - grid.centreZ(k - 1));
    }

    private static int cellI(final VoxelGrid grid, final int cell) {
        return cell / (grid.ny() * grid.nz());
    }

    private static int cellJ(final VoxelGrid grid, final int cell) {
        return (cell / grid.nz()) % grid.ny();
    }

    private static int cellK(final VoxelGrid grid, final int cell) {
        return cell % grid.nz();
    }

    private record DirichletResult(double[] potential, double[] field, double[] currentDensity,
                                   double[] voltages, double[] currents, double power,
                                   int iterations, double residual, boolean converged) {
    }
}
