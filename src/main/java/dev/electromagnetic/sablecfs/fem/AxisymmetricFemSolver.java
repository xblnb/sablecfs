package dev.electromagnetic.sablecfs.fem;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicLong;

public final class AxisymmetricFemSolver {

    public static final double DEFAULT_TOLERANCE = 1.0e-8;
    public static final int DEFAULT_MAX_ITERATIONS = 2000;
    private static final AtomicLong VERSION = new AtomicLong();
    private static final double[] GAUSS2 = {-0.5773502691896258, 0.5773502691896258};
    private static final double[] GAUSS3 = {-0.7745966692414834, 0.0, 0.7745966692414834};
    private static final double[] WEIGHT3 = {5.0 / 9.0, 8.0 / 9.0, 5.0 / 9.0};

    public static final class Result {

        private final AxisymmetricFemSolution solution;
        private final boolean converged;
        private final int iterations;
        private final double residual;
        private final int nodes;
        private final int unknownNodes;
        private final int cells;
        private final long solveNanos;

        Result(AxisymmetricFemSolution solution, boolean converged, int iterations, double residual,
               int nodes, int unknownNodes, int cells, long solveNanos) {
            this.solution = solution;
            this.converged = converged;
            this.iterations = iterations;
            this.residual = residual;
            this.nodes = nodes;
            this.unknownNodes = unknownNodes;
            this.cells = cells;
            this.solveNanos = solveNanos;
        }

        public AxisymmetricFemSolution solution() {
            return solution;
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

        public int nodes() {
            return nodes;
        }

        public int unknownNodes() {
            return unknownNodes;
        }

        public int cells() {
            return cells;
        }

        public long solveNanos() {
            return solveNanos;
        }
    }

    private final AxisymmetricFieldProblem problem;
    private final double[] radial;
    private final double[] axial;
    private final int radialCount;
    private final int axialCount;
    private final int[][] index;
    private final int unknownCount;
    private int[] rowStart;
    private int[] columnIndex;
    private double[] value;
    private final double[] diagonal;
    private final double[] rhs;
    private final double[] cellMu;
    private final double[] baseRhs;
    private double[] previous;
    private double currentScale = 1.0;
    private int lastIterations;
    private double lastResidual;

    public AxisymmetricFemSolver(AxisymmetricFieldProblem problem) {
        if (problem == null) {
            throw new IllegalArgumentException("problem must not be null");
        }
        this.problem = problem;
        this.radial = buildRadial(problem);
        this.axial = buildAxial(problem);
        this.radialCount = radial.length;
        this.axialCount = axial.length;
        this.index = new int[radialCount][axialCount];
        int counter = 0;
        for (int i = 0; i < radialCount; i++) {
            for (int j = 0; j < axialCount; j++) {
                if (i == 0 || i == radialCount - 1 || j == 0 || j == axialCount - 1) {
                    index[i][j] = -1;
                } else {
                    index[i][j] = counter++;
                }
            }
        }
        this.unknownCount = counter;
        this.rhs = new double[unknownCount];
        int cellCount = (radialCount - 1) * (axialCount - 1);
        this.cellMu = new double[cellCount];
        assembleStiffness();
        this.diagonal = extractDiagonal();
        applySourceTerms();
        this.baseRhs = rhs.clone();
    }

    public AxisymmetricFieldProblem problem() {
        return problem;
    }

    public int unknownCount() {
        return unknownCount;
    }

    public int cellCount() {
        return cellMu.length;
    }

    public Result solve() {
        return solve(DEFAULT_TOLERANCE, DEFAULT_MAX_ITERATIONS);
    }

    public Result solve(double tolerance, int maxIterations) {
        long start = System.nanoTime();
        double[] solution = previous != null && previous.length == unknownCount
                ? previous.clone() : new double[unknownCount];
        double[] residual = new double[unknownCount];
        double[] preconditioned = new double[unknownCount];
        double[] direction = new double[unknownCount];
        double[] product = new double[unknownCount];
        multiply(solution, product);
        double rhsNorm = 0.0;
        for (int i = 0; i < unknownCount; i++) {
            residual[i] = rhs[i] - product[i];
            rhsNorm += rhs[i] * rhs[i];
        }
        rhsNorm = Math.sqrt(rhsNorm);
        boolean converged = false;
        int iteration = 0;
        double relative = rhsNorm > 0.0 ? Math.sqrt(dot(residual, residual)) / rhsNorm : 0.0;
        if (rhsNorm == 0.0 || relative <= tolerance) {
            converged = true;
        } else {
            for (int i = 0; i < unknownCount; i++) {
                preconditioned[i] = residual[i] / diagonal[i];
                direction[i] = preconditioned[i];
            }
            double rz = dot(residual, preconditioned);
            for (iteration = 1; iteration <= maxIterations; iteration++) {
                multiply(direction, product);
                double pAp = dot(direction, product);
                if (!(pAp > 0.0) || !Double.isFinite(pAp)) {
                    break;
                }
                double alpha = rz / pAp;
                for (int i = 0; i < unknownCount; i++) {
                    solution[i] += alpha * direction[i];
                    residual[i] -= alpha * product[i];
                }
                double residualNorm = Math.sqrt(dot(residual, residual));
                relative = rhsNorm > 0.0 ? residualNorm / rhsNorm : 0.0;
                if (!Double.isFinite(relative)) {
                    break;
                }
                if (relative <= tolerance) {
                    converged = true;
                    break;
                }
                for (int i = 0; i < unknownCount; i++) {
                    preconditioned[i] = residual[i] / diagonal[i];
                }
                double rzNext = dot(residual, preconditioned);
                double beta = rzNext / rz;
                rz = rzNext;
                for (int i = 0; i < unknownCount; i++) {
                    direction[i] = preconditioned[i] + beta * direction[i];
                }
            }
            iteration = Math.min(iteration, maxIterations);
        }
        lastIterations = iteration;
        lastResidual = relative;
        boolean finite = true;
        for (double v : solution) {
            if (!Double.isFinite(v)) {
                finite = false;
                break;
            }
        }
        long elapsed = System.nanoTime() - start;
        if (!finite || !converged) {
            return new Result(null, false, iteration, relative, radialCount * axialCount,
                    unknownCount, cellMu.length, elapsed);
        }
        previous = solution.clone();
        AxisymmetricFemSolution field = new AxisymmetricFemSolution(problem, radial, axial, index, solution,
                cellMu, radialCount, axialCount, VERSION.incrementAndGet(), cellMu.length);
        return new Result(field, true, iteration, relative, radialCount * axialCount,
                unknownCount, cellMu.length, elapsed);
    }

    public int lastIterations() {
        return lastIterations;
    }

    public void clearWarmStart() {
        previous = null;
    }

    public void setCurrentScale(double scale) {
        if (!(scale > 0.0) || !Double.isFinite(scale)) {
            throw new IllegalArgumentException("current scale must be positive and finite");
        }
        double ratio = scale / currentScale;
        for (int i = 0; i < rhs.length; i++) {
            rhs[i] = baseRhs[i] * scale;
        }
        if (previous != null) {
            for (int i = 0; i < previous.length; i++) {
                previous[i] *= ratio;
            }
        }
        currentScale = scale;
    }

    public double currentScale() {
        return currentScale;
    }

    public boolean hasWarmStart() {
        return previous != null;
    }

    public double lastResidual() {
        return lastResidual;
    }

    private void assembleStiffness() {
        int cellCount = (radialCount - 1) * (axialCount - 1);
        double[] cellStiffness = new double[cellCount * 16];
        int cursor = 0;
        for (int i = 0; i < radialCount - 1; i++) {
            double r0 = radial[i];
            double r1 = radial[i + 1];
            for (int j = 0; j < axialCount - 1; j++) {
                double z0 = axial[j];
                double z1 = axial[j + 1];
                double mu = EmConstants.MU_0 * problem.relativePermeability(0.5 * (r0 + r1), 0.5 * (z0 + z1));
                cellMu[cursor] = mu;
                double[] ke = new double[16];
                for (double xg : GAUSS2) {
                    for (double yg : GAUSS2) {
                        double r = 0.5 * (r0 + r1) + 0.5 * (r1 - r0) * xg;
                        double z = 0.5 * (z0 + z1) + 0.5 * (z1 - z0) * yg;
                        double xi = (r - r0) / (r1 - r0);
                        double eta = (z - z0) / (z1 - z0);
                        double n0 = (1 - xi) * (1 - eta);
                        double n1 = xi * (1 - eta);
                        double n2 = xi * eta;
                        double n3 = (1 - xi) * eta;
                        double nr0 = -(1 - eta) / (r1 - r0);
                        double nr1 = (1 - eta) / (r1 - r0);
                        double nr2 = eta / (r1 - r0);
                        double nr3 = -eta / (r1 - r0);
                        double nz0 = -(1 - xi) / (z1 - z0);
                        double nz1 = -xi / (z1 - z0);
                        double nz2 = xi / (z1 - z0);
                        double nz3 = (1 - xi) / (z1 - z0);
                        double[] n = {n0, n1, n2, n3};
                        double[] nr = {nr0, nr1, nr2, nr3};
                        double[] nz = {nz0, nz1, nz2, nz3};
                        double scale = 0.25 * (r1 - r0) * (z1 - z0) / mu;
                        for (int a = 0; a < 4; a++) {
                            for (int b = 0; b < 4; b++) {
                                ke[a * 4 + b] += scale * (r * nz[a] * nz[b] + n[a] * n[b] / r
                                        + n[a] * nr[b] + nr[a] * n[b] + r * nr[a] * nr[b]);
                            }
                        }
                    }
                }
                System.arraycopy(ke, 0, cellStiffness, cursor * 16, 16);
                cursor++;
            }
        }
        int[] columns = new int[unknownCount * 12];
        double[] entries = new double[unknownCount * 12];
        int[] lengths = new int[unknownCount];
        for (int i = 1; i < radialCount - 1; i++) {
            for (int j = 1; j < axialCount - 1; j++) {
                int row = index[i][j];
                int begin = row * 12;
                int size = 0;
                for (int cellRadial = i - 1; cellRadial <= i; cellRadial++) {
                    if (cellRadial < 0 || cellRadial >= radialCount - 1) {
                        continue;
                    }
                    for (int cellAxial = j - 1; cellAxial <= j; cellAxial++) {
                        if (cellAxial < 0 || cellAxial >= axialCount - 1) {
                            continue;
                        }
                        int localRow;
                        if (cellRadial == i - 1) {
                            localRow = cellAxial == j - 1 ? 2 : 1;
                        } else {
                            localRow = cellAxial == j - 1 ? 3 : 0;
                        }
                        int cell = cellRadial * (axialCount - 1) + cellAxial;
                        int base = cell * 16 + localRow * 4;
                        int[] cornerRows = {
                                index[cellRadial][cellAxial],
                                index[cellRadial + 1][cellAxial],
                                index[cellRadial + 1][cellAxial + 1],
                                index[cellRadial][cellAxial + 1]
                        };
                        for (int b = 0; b < 4; b++) {
                            int column = cornerRows[b];
                            if (column < 0) {
                                continue;
                            }
                            double contribution = cellStiffness[base + b];
                            int found = -1;
                            for (int k = 0; k < size; k++) {
                                if (columns[begin + k] == column) {
                                    found = k;
                                    break;
                                }
                            }
                            if (found >= 0) {
                                entries[begin + found] += contribution;
                            } else {
                                columns[begin + size] = column;
                                entries[begin + size] = contribution;
                                size++;
                            }
                        }
                    }
                }
                lengths[row] = size;
            }
        }
        int total = 0;
        for (int row = 0; row < unknownCount; row++) {
            total += lengths[row];
        }
        this.rowStart = new int[unknownCount + 1];
        this.columnIndex = new int[total];
        this.value = new double[total];
        int position = 0;
        for (int row = 0; row < unknownCount; row++) {
            rowStart[row] = position;
            int begin = row * 12;
            for (int k = 0; k < lengths[row]; k++) {
                columnIndex[position] = columns[begin + k];
                value[position] = entries[begin + k];
                position++;
            }
        }
        rowStart[unknownCount] = position;
    }

    private double[] extractDiagonal() {
        double[] diag = new double[unknownCount];
        for (int row = 0; row < unknownCount; row++) {
            double sum = 0.0;
            for (int k = rowStart[row]; k < rowStart[row + 1]; k++) {
                if (columnIndex[k] == row) {
                    sum = value[k];
                    break;
                }
            }
            diag[row] = sum;
        }
        return diag;
    }

    private void applySourceTerms() {
        for (AxisymmetricFieldProblem.Sheet sheet : problem.sheets()) {
            int i = locate(radial, sheet.radius());
            if (i < 0) {
                throw new IllegalStateException("current sheet radius is not a grid node");
            }
            for (int j = 0; j < axialCount - 1; j++) {
                double low = Math.max(axial[j], sheet.zMin());
                double high = Math.min(axial[j + 1], sheet.zMax());
                if (!(high > low)) {
                    continue;
                }
                double weight = 0.5 * sheet.surfaceCurrent() * sheet.radius() * (high - low);
                int lower = index[i][j];
                int upper = index[i][j + 1];
                if (lower >= 0) {
                    rhs[lower] += weight;
                }
                if (upper >= 0) {
                    rhs[upper] += weight;
                }
            }
        }
    }

    private void multiply(double[] vector, double[] out) {
        for (int row = 0; row < unknownCount; row++) {
            double sum = 0.0;
            for (int k = rowStart[row]; k < rowStart[row + 1]; k++) {
                sum += value[k] * vector[columnIndex[k]];
            }
            out[row] = sum;
        }
    }

    private static double dot(double[] a, double[] b) {
        double sum = 0.0;
        for (int i = 0; i < a.length; i++) {
            sum += a[i] * b[i];
        }
        return sum;
    }

    private static int locate(double[] grid, double value) {
        double best = Double.MAX_VALUE;
        int bestIndex = -1;
        for (int i = 0; i < grid.length; i++) {
            double distance = Math.abs(grid[i] - value);
            if (distance < best) {
                best = distance;
                bestIndex = i;
            }
        }
        double scale = Math.max(1.0, Math.abs(value));
        return best <= 1.0e-9 * scale ? bestIndex : -1;
    }

    static double[] buildRadial(AxisymmetricFieldProblem problem) {
        double outer = problem.outerExtent();
        TreeSet<Double> required = new TreeSet<>();
        double maxRequired = 0.0;
        for (AxisymmetricFieldProblem.Sheet sheet : problem.sheets()) {
            required.add(sheet.radius());
            maxRequired = Math.max(maxRequired, sheet.radius());
        }
        for (AxisymmetricFieldProblem.Region region : problem.regions()) {
            if (region.radialMin() > 0.0) {
                required.add(region.radialMin());
            }
            required.add(region.radialMax());
            maxRequired = Math.max(maxRequired, region.radialMax());
        }
        int target = problem.radialNodes();
        int innerCount = Math.max(12, (int) Math.round(0.45 * (target - 1)));
        List<Double> nodes = new ArrayList<>();
        for (int i = 0; i < innerCount; i++) {
            nodes.add(maxRequired * i / (innerCount - 1.0));
        }
        for (double value : required) {
            if (value > 0.0 && value < maxRequired) {
                insert(nodes, value);
            }
        }
        nodes.sort(Double::compare);
        double[] tailFactors = {1.125, 1.25, 1.375, 1.55, 1.8, 2.1};
        for (double factor : tailFactors) {
            double value = maxRequired * factor;
            if (value < outer * 0.95) {
                insert(nodes, value);
            }
        }
        double start = nodes.get(nodes.size() - 1);
        int outerCount = Math.max(4, target - nodes.size());
        double ratio = Math.pow(outer / start, 1.0 / outerCount);
        for (int i = 1; i <= outerCount; i++) {
            nodes.add(start * Math.pow(ratio, i));
        }
        double[] grid = new double[nodes.size()];
        for (int i = 0; i < grid.length; i++) {
            grid[i] = nodes.get(i);
        }
        return grid;
    }

    static double[] buildAxial(AxisymmetricFieldProblem problem) {
        double outer = problem.outerExtent();
        TreeSet<Double> required = new TreeSet<>();
        double maxRequired = 0.0;
        for (AxisymmetricFieldProblem.Sheet sheet : problem.sheets()) {
            required.add(sheet.zMin());
            required.add(sheet.zMax());
            maxRequired = Math.max(maxRequired, Math.max(Math.abs(sheet.zMin()), Math.abs(sheet.zMax())));
        }
        for (AxisymmetricFieldProblem.Region region : problem.regions()) {
            required.add(region.zMin());
            required.add(region.zMax());
            maxRequired = Math.max(maxRequired, Math.max(Math.abs(region.zMin()), Math.abs(region.zMax())));
        }
        for (double anchor : problem.axialAnchors()) {
            required.add(anchor);
            required.add(-anchor);
            maxRequired = Math.max(maxRequired, anchor);
        }
        double coreEnd = Math.min(outer * 0.9, Math.max(1.35 * maxRequired, 0.25));
        int target = problem.axialNodes();
        int coreCount = Math.max(9, (int) Math.round(0.62 * (target - 1)) + 1);
        if ((coreCount & 1) == 0) {
            coreCount++;
        }
        List<Double> nodes = new ArrayList<>();
        for (int i = 0; i < coreCount; i++) {
            nodes.add(-coreEnd + 2.0 * coreEnd * i / (coreCount - 1.0));
        }
        for (double value : required) {
            if (Math.abs(value) < coreEnd && Math.abs(value) > 0.0) {
                insert(nodes, value);
            }
        }
        insert(nodes, -coreEnd);
        insert(nodes, coreEnd);
        int sideCount = Math.max(2, (target - nodes.size()) / 2);
        double ratio = Math.pow(outer / coreEnd, 1.0 / sideCount);
        for (int i = 1; i <= sideCount; i++) {
            double value = coreEnd * Math.pow(ratio, i);
            nodes.add(value);
            nodes.add(-value);
        }
        nodes.sort(Double::compare);
        double[] grid = new double[nodes.size()];
        for (int i = 0; i < grid.length; i++) {
            grid[i] = nodes.get(i);
        }
        return grid;
    }

    private static void insert(List<Double> nodes, double value) {
        for (double existing : nodes) {
            double scale = Math.max(1.0, Math.abs(value));
            if (Math.abs(existing - value) <= 1.0e-9 * scale) {
                return;
            }
        }
        nodes.add(value);
        nodes.sort(Double::compare);
    }

    static double interpolate(double[][] table, double[] gridX, double[] gridY, double x, double y) {
        int i = locateInterval(gridX, x);
        int j = locateInterval(gridY, y);
        double x0 = gridX[i];
        double x1 = gridX[i + 1];
        double y0 = gridY[j];
        double y1 = gridY[j + 1];
        double fx = clamp((x - x0) / (x1 - x0));
        double fy = clamp((y - y0) / (y1 - y0));
        double v00 = table[i][j];
        double v10 = table[i + 1][j];
        double v11 = table[i + 1][j + 1];
        double v01 = table[i][j + 1];
        return (1 - fx) * (1 - fy) * v00 + fx * (1 - fy) * v10 + fx * fy * v11 + (1 - fx) * fy * v01;
    }

    static int locateInterval(double[] grid, double value) {
        int low = 0;
        int high = grid.length - 1;
        if (value <= grid[low]) {
            return low;
        }
        if (value >= grid[high]) {
            return high - 1;
        }
        while (high - low > 1) {
            int mid = (low + high) >>> 1;
            if (grid[mid] <= value) {
                low = mid;
            } else {
                high = mid;
            }
        }
        return low;
    }

    static double clamp(double value) {
        if (value < 0.0) {
            return 0.0;
        }
        if (value > 1.0) {
            return 1.0;
        }
        return value;
    }
}
