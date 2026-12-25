package dev.electromagnetic.sablecfs.fem;

import java.util.concurrent.atomic.AtomicLong;

public final class VoxelFemSolver {

    public static final double DEFAULT_TOLERANCE = 1.0e-8;
    public static final int DEFAULT_MAX_ITERATIONS = 2000;
    public static final int DEFAULT_NONLINEAR_ITERATIONS = 4;
    private static final AtomicLong VERSION = new AtomicLong();

    public static final class Result {

        private final VoxelFemSolution solution;
        private final boolean converged;
        private final int iterations;
        private final double residual;
        private final int cells;
        private final int unknownCount;
        private final int nonlinearIterations;
        private final long solveNanos;

        Result(VoxelFemSolution solution, boolean converged, int iterations, double residual,
               int cells, int unknownCount, int nonlinearIterations, long solveNanos) {
            this.solution = solution;
            this.converged = converged;
            this.iterations = iterations;
            this.residual = residual;
            this.cells = cells;
            this.unknownCount = unknownCount;
            this.nonlinearIterations = nonlinearIterations;
            this.solveNanos = solveNanos;
        }

        public VoxelFemSolution solution() {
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

        public int cells() {
            return cells;
        }

        public int unknownCount() {
            return unknownCount;
        }

        public int nonlinearIterations() {
            return nonlinearIterations;
        }

        public long solveNanos() {
            return solveNanos;
        }
    }

    private final VoxelFieldProblem problem;
    private final VoxelGrid grid;
    private final VoxelFieldProblem.Material[] materials;
    private final int[] cellMaterial;
    private final double[] cellMu;
    private final double[] cellM;
    private final double[] hsCell;
    private final double[] faceMDot;
    private final int[] cellUnknown;
    private final int[] unknownToCell;
    private final int unknownCount;
    private final int[] neighbour;
    private final double[] faceGeometry;
    private final double[] faceArea;
    private final double[] faceInverseDistance;
    private final double[] faceHsDot;
    private final double[] faceMu;
    private final double[] faceDirichlet;
    private final double[] coefficient;
    private final double[] rhs;
    private final double[] diagonal;
    private final int[] cellI;
    private final int[] cellJ;
    private final int[] cellK;
    private MagneticFieldSource currentSource;
    private double[] previous;
    private double[] previousPrevious;
    private boolean extrapolateWarmStart;
    private int lastIterations;
    private double lastResidual;
    private int lastNonlinearIterations;
    private double[] lastPhi;

    public VoxelFemSolver(VoxelFieldProblem problem) {
        if (problem == null) {
            throw new IllegalArgumentException("problem must not be null");
        }
        this.problem = problem;
        this.currentSource = problem.source();
        this.grid = problem.buildGrid();
        int total = grid.cellCount();
        this.materials = problem.materials().toArray(new VoxelFieldProblem.Material[0]);
        this.cellMaterial = new int[total];
        this.cellMu = new double[total];
        this.cellM = new double[total * 3];
        this.hsCell = new double[total * 3];
        this.cellUnknown = new int[total];
        java.util.Arrays.fill(cellUnknown, -1);
        int nx = grid.nx();
        int ny = grid.ny();
        int nz = grid.nz();
        double[] scratch = new double[3];
        for (int i = 0; i < nx; i++) {
            for (int j = 0; j < ny; j++) {
                for (int k = 0; k < nz; k++) {
                    int cell = grid.index(i, j, k);
                    int material = problem.lookup().materialAt(grid.centreX(i), grid.centreY(j), grid.centreZ(k));
                    if (material < 0 || material >= materials.length) {
                        material = 0;
                    }
                    cellMaterial[cell] = material;
                    cellMu[cell] = EmConstants.MU_0 * materials[material].muRelative();
                    problem.source().sampleH(grid.centreX(i), grid.centreY(j), grid.centreZ(k), scratch);
                    hsCell[cell * 3] = scratch[0];
                    hsCell[cell * 3 + 1] = scratch[1];
                    hsCell[cell * 3 + 2] = scratch[2];
                    if (problem.magnetisation() != null) {
                        problem.magnetisation().magnetisationAt(grid.centreX(i), grid.centreY(j),
                                grid.centreZ(k), scratch);
                        cellM[cell * 3] = scratch[0];
                        cellM[cell * 3 + 1] = scratch[1];
                        cellM[cell * 3 + 2] = scratch[2];
                    }
                }
            }
        }
        int counter = 0;
        for (int i = 1; i < nx - 1; i++) {
            for (int j = 1; j < ny - 1; j++) {
                for (int k = 1; k < nz - 1; k++) {
                    int cell = grid.index(i, j, k);
                    cellUnknown[cell] = counter;
                    counter++;
                }
            }
        }
        this.unknownCount = counter;
        this.unknownToCell = new int[unknownCount];
        this.cellI = new int[unknownCount];
        this.cellJ = new int[unknownCount];
        this.cellK = new int[unknownCount];
        for (int i = 1; i < nx - 1; i++) {
            for (int j = 1; j < ny - 1; j++) {
                for (int k = 1; k < nz - 1; k++) {
                    int cell = grid.index(i, j, k);
                    int unknown = cellUnknown[cell];
                    unknownToCell[unknown] = cell;
                    cellI[unknown] = i;
                    cellJ[unknown] = j;
                    cellK[unknown] = k;
                }
            }
        }
        this.neighbour = new int[unknownCount * 6];
        this.faceGeometry = new double[unknownCount * 6];
        this.faceArea = new double[unknownCount * 6];
        this.faceInverseDistance = new double[unknownCount * 6];
        this.faceHsDot = new double[unknownCount * 6];
        this.faceMDot = new double[unknownCount * 6];
        this.faceMu = new double[unknownCount * 6];
        this.faceDirichlet = new double[unknownCount * 6];
        this.coefficient = new double[unknownCount * 6];
        this.rhs = new double[unknownCount];
        this.diagonal = new double[unknownCount];
        buildFaces();
        refreshSourceSamples();
        updateCoefficients();
    }

    public void updateSource(MagneticFieldSource source) {
        if (source == null) {
            throw new IllegalArgumentException("source must not be null");
        }
        boolean curlFree = source instanceof CurlFreeMagneticFieldSource;
        if (curlFree != problem.totalPotential()) {
            throw new IllegalArgumentException("source formulation mismatch");
        }
        this.currentSource = source;
        refreshSourceSamples();
        updateCoefficients();
    }

    public void clearWarmStart() {
        previous = null;
        previousPrevious = null;
    }

    public boolean hasWarmStart() {
        return previous != null;
    }

    public void setExtrapolatedWarmStart(boolean enabled) {
        this.extrapolateWarmStart = enabled;
    }

    public void scaleWarmStart(double factor) {
        if (!(factor > 0.0) || !Double.isFinite(factor)) {
            throw new IllegalArgumentException("warm start scale must be positive and finite");
        }
        if (previous != null) {
            for (int i = 0; i < previous.length; i++) {
                previous[i] *= factor;
            }
        }
        if (previousPrevious != null) {
            for (int i = 0; i < previousPrevious.length; i++) {
                previousPrevious[i] *= factor;
            }
        }
    }

    private void buildFaces() {
        double[] scratch = new double[3];
        for (int unknown = 0; unknown < unknownCount; unknown++) {
            int i = cellI[unknown];
            int j = cellJ[unknown];
            int k = cellK[unknown];
            double cx = grid.centreX(i);
            double cy = grid.centreY(j);
            double cz = grid.centreZ(k);
            for (int axis = 0; axis < 3; axis++) {
                for (int signIndex = 0; signIndex < 2; signIndex++) {
                    int sign = signIndex == 0 ? -1 : 1;
                    int face = axis * 2 + signIndex;
                    int ni = i;
                    int nj = j;
                    int nk = k;
                    if (axis == 0) {
                        ni += sign;
                    } else if (axis == 1) {
                        nj += sign;
                    } else {
                        nk += sign;
                    }
                    int neighbourCell = grid.index(ni, nj, nk);
                    int neighbourUnknown = cellUnknown[neighbourCell];
                    neighbour[unknown * 6 + face] = neighbourUnknown;
                    double neighbourCx = grid.centreX(ni);
                    double neighbourCy = grid.centreY(nj);
                    double neighbourCz = grid.centreZ(nk);
                    double faceX = 0.5 * (cx + neighbourCx);
                    double faceY = 0.5 * (cy + neighbourCy);
                    double faceZ = 0.5 * (cz + neighbourCz);
                    double distance = Math.sqrt((neighbourCx - cx) * (neighbourCx - cx)
                            + (neighbourCy - cy) * (neighbourCy - cy)
                            + (neighbourCz - cz) * (neighbourCz - cz));
                    double area;
                    if (axis == 0) {
                        area = grid.widthY(j) * grid.widthZ(k);
                    } else if (axis == 1) {
                        area = grid.widthX(i) * grid.widthZ(k);
                    } else {
                        area = grid.widthX(i) * grid.widthY(j);
                    }
                    faceGeometry[unknown * 6 + face] = area / distance;
                    faceArea[unknown * 6 + face] = area;
                    faceInverseDistance[unknown * 6 + face] = 1.0 / distance;
                }
            }
        }
    }

    private void refreshSourceSamples() {
        double[] scratch = new double[3];
        for (int unknown = 0; unknown < unknownCount; unknown++) {
            int i = cellI[unknown];
            int j = cellJ[unknown];
            int k = cellK[unknown];
            int selfCell = grid.index(i, j, k);
            double cx = grid.centreX(i);
            double cy = grid.centreY(j);
            double cz = grid.centreZ(k);
            for (int axis = 0; axis < 3; axis++) {
                for (int signIndex = 0; signIndex < 2; signIndex++) {
                    int sign = signIndex == 0 ? -1 : 1;
                    int face = axis * 2 + signIndex;
                    int ni = i;
                    int nj = j;
                    int nk = k;
                    if (axis == 0) {
                        ni += sign;
                    } else if (axis == 1) {
                        nj += sign;
                    } else {
                        nk += sign;
                    }
                    int neighbourCell = grid.index(ni, nj, nk);
                    int neighbourUnknown = cellUnknown[neighbourCell];
                    double neighbourCx = grid.centreX(ni);
                    double neighbourCy = grid.centreY(nj);
                    double neighbourCz = grid.centreZ(nk);
                    double faceX = 0.5 * (cx + neighbourCx);
                    double faceY = 0.5 * (cy + neighbourCy);
                    double faceZ = 0.5 * (cz + neighbourCz);
                    currentSource.sampleH(faceX, faceY, faceZ, scratch);
                    double normalDot = sign * (axis == 0 ? scratch[0] : (axis == 1 ? scratch[1] : scratch[2]));
                    faceHsDot[unknown * 6 + face] = normalDot;
                    faceMDot[unknown * 6 + face] = sign * 0.5
                            * (cellM[selfCell * 3 + axis] + cellM[neighbourCell * 3 + axis]);
                    if (problem.totalPotential() && neighbourUnknown < 0) {
                        faceDirichlet[unknown * 6 + face] = ((CurlFreeMagneticFieldSource) currentSource)
                                .potentialAt(neighbourCx, neighbourCy, neighbourCz);
                    }
                }
            }
        }
    }

    private void updateCoefficients() {
        java.util.Arrays.fill(rhs, 0.0);
        java.util.Arrays.fill(diagonal, 0.0);
        for (int unknown = 0; unknown < unknownCount; unknown++) {
            int cell = unknownToCell[unknown];
            double selfMu = cellMu[cell];
            for (int face = 0; face < 6; face++) {
                int neighbourUnknown = neighbour[unknown * 6 + face];
                int neighbourCell = neighbourUnknown >= 0
                        ? unknownToCell[neighbourUnknown] : neighbourCellOf(unknown, face);
                double neighbourMu = cellMu[neighbourCell];
                double harmonic = 2.0 * selfMu * neighbourMu / (selfMu + neighbourMu);
                double c = harmonic * faceGeometry[unknown * 6 + face];
                coefficient[unknown * 6 + face] = c;
                faceMu[unknown * 6 + face] = harmonic;
                diagonal[unknown] += c;
                if (problem.totalPotential()) {
                    rhs[unknown] += c * faceDirichlet[unknown * 6 + face];
                } else {
                    rhs[unknown] -= harmonic * faceArea[unknown * 6 + face] * faceHsDot[unknown * 6 + face];
                    rhs[unknown] -= EmConstants.MU_0 * faceArea[unknown * 6 + face]
                            * faceMDot[unknown * 6 + face];
                }
            }
        }
    }

    private int neighbourCellOf(int unknown, int face) {
        int i = cellI[unknown];
        int j = cellJ[unknown];
        int k = cellK[unknown];
        int axis = face / 2;
        int sign = (face & 1) == 0 ? -1 : 1;
        if (axis == 0) {
            i += sign;
        } else if (axis == 1) {
            j += sign;
        } else {
            k += sign;
        }
        return grid.index(i, j, k);
    }

    public VoxelGrid grid() {
        return grid;
    }

    public int unknownCount() {
        return unknownCount;
    }

    public Result solve() {
        return solve(DEFAULT_TOLERANCE, DEFAULT_MAX_ITERATIONS, DEFAULT_NONLINEAR_ITERATIONS);
    }

    public Result solve(double tolerance, int maxIterations, int maxNonlinearIterations) {
        long start = System.nanoTime();
        boolean nonlinear = false;
        for (VoxelFieldProblem.Material material : materials) {
            if (material.saturationTesla() > 0.0) {
                nonlinear = true;
                break;
            }
        }
        double[] phi;
        if (previous != null && previous.length == unknownCount) {
            if (extrapolateWarmStart && previousPrevious != null && previousPrevious.length == unknownCount) {
                phi = new double[unknownCount];
                for (int i = 0; i < unknownCount; i++) {
                    phi[i] = 2.0 * previous[i] - previousPrevious[i];
                }
            } else {
                phi = previous.clone();
            }
        } else {
            phi = new double[unknownCount];
        }
        int totalIterations = 0;
        double residual = 0.0;
        boolean converged = true;
        int nonlinearIterations = 0;
        double[] magneticField = new double[unknownCount * 3];
        for (int outer = 0; ; outer++) {
            if (outer > 0) {
                updateCoefficients();
            }
            CgOutcome outcome = conjugateGradient(phi, tolerance, maxIterations);
            totalIterations += outcome.iterations;
            residual = outcome.relative;
            nonlinearIterations = outer + 1;
            if (!outcome.converged || !outcome.finite) {
                converged = false;
                break;
            }
            computeField(phi, magneticField);
            if (!nonlinear || outer + 1 >= maxNonlinearIterations) {
                break;
            }
            if (!updateMuFromField(magneticField)) {
                break;
            }
        }
        long elapsed = System.nanoTime() - start;
        if (!converged) {
            return new Result(null, false, totalIterations, residual, grid.cellCount(),
                    unknownCount, nonlinearIterations, elapsed);
        }
        double[] fullH = new double[grid.cellCount() * 3];
        double[] fullB = new double[grid.cellCount() * 3];
        for (int unknown = 0; unknown < unknownCount; unknown++) {
            int cell = unknownToCell[unknown];
            double mu = cellMu[cell];
            for (int component = 0; component < 3; component++) {
                double h = magneticField[unknown * 3 + component];
                fullH[cell * 3 + component] = h;
                fullB[cell * 3 + component] = mu * h
                        + EmConstants.MU_0 * cellM[cell * 3 + component];
            }
        }
        fillBoundaryFields(fullH, fullB);
        double energy = 0.0;
        for (int cell = 0; cell < grid.cellCount(); cell++) {
            double weight = gridVolume(cell);
            energy += 0.5 * weight * (fullB[cell * 3] * fullH[cell * 3]
                    + fullB[cell * 3 + 1] * fullH[cell * 3 + 1]
                    + fullB[cell * 3 + 2] * fullH[cell * 3 + 2]);
        }
        previousPrevious = previous;
        previous = phi.clone();
        lastPhi = phi;
        lastIterations = totalIterations;
        lastResidual = residual;
        lastNonlinearIterations = nonlinearIterations;
        VoxelFemSolution solution = new VoxelFemSolution(problem, grid, fullB, fullH, cellMu, energy,
                VERSION.incrementAndGet(), nonlinearIterations);
        return new Result(solution, true, totalIterations, residual, grid.cellCount(),
                unknownCount, nonlinearIterations, elapsed);
    }

    private double gridVolume(int cell) {
        int nz = grid.nz();
        int ny = grid.ny();
        int i = cell / (ny * nz);
        int remainder = cell % (ny * nz);
        int j = remainder / nz;
        int k = remainder % nz;
        return grid.volume(i, j, k);
    }

    private void fillBoundaryFields(double[] fullH, double[] fullB) {
        int nx = grid.nx();
        int ny = grid.ny();
        int nz = grid.nz();
        for (int i = 0; i < nx; i++) {
            for (int j = 0; j < ny; j++) {
                for (int k = 0; k < nz; k++) {
                    int cell = grid.index(i, j, k);
                    if (cellUnknown[cell] >= 0) {
                        continue;
                    }
                    int ii = Math.max(1, Math.min(nx - 2, i));
                    int jj = Math.max(1, Math.min(ny - 2, j));
                    int kk = Math.max(1, Math.min(nz - 2, k));
                    int source = grid.index(ii, jj, kk);
                    double mu = cellMu[cell];
                    for (int component = 0; component < 3; component++) {
                        double h = fullH[source * 3 + component];
                        fullH[cell * 3 + component] = h;
                        fullB[cell * 3 + component] = mu * h
                                + EmConstants.MU_0 * cellM[cell * 3 + component];
                    }
                }
            }
        }
    }

    private void computeField(double[] phi, double[] outH) {
        if (problem.totalPotential()) {
            for (int unknown = 0; unknown < unknownCount; unknown++) {
                double hPlus = surfaceGradient(unknown, 1, phi);
                double hMinus = surfaceGradient(unknown, 0, phi);
                outH[unknown * 3] = 0.5 * (hPlus - hMinus);
                hPlus = surfaceGradient(unknown, 3, phi);
                hMinus = surfaceGradient(unknown, 2, phi);
                outH[unknown * 3 + 1] = 0.5 * (hPlus - hMinus);
                hPlus = surfaceGradient(unknown, 5, phi);
                hMinus = surfaceGradient(unknown, 4, phi);
                outH[unknown * 3 + 2] = 0.5 * (hPlus - hMinus);
            }
            return;
        }
        for (int unknown = 0; unknown < unknownCount; unknown++) {
            int cell = unknownToCell[unknown];
            double mu = cellMu[cell];
            double mx = EmConstants.MU_0 * cellM[cell * 3];
            double my = EmConstants.MU_0 * cellM[cell * 3 + 1];
            double mz = EmConstants.MU_0 * cellM[cell * 3 + 2];
            double bx = 0.5 * (faceFlux(unknown, 1, phi) - faceFlux(unknown, 0, phi));
            double by = 0.5 * (faceFlux(unknown, 3, phi) - faceFlux(unknown, 2, phi));
            double bz = 0.5 * (faceFlux(unknown, 5, phi) - faceFlux(unknown, 4, phi));
            outH[unknown * 3] = (bx - mx) / mu;
            outH[unknown * 3 + 1] = (by - my) / mu;
            outH[unknown * 3 + 2] = (bz - mz) / mu;
        }
    }

    private double surfaceGradient(int unknown, int face, double[] phi) {
        int index = unknown * 6 + face;
        int neighbourUnknown = neighbour[index];
        double neighbourPhi = neighbourUnknown >= 0 ? phi[neighbourUnknown] : faceDirichlet[index];
        return (phi[unknown] - neighbourPhi) * faceInverseDistance[index];
    }

    private double faceFlux(int unknown, int face, double[] phi) {
        int index = unknown * 6 + face;
        int neighbourUnknown = neighbour[index];
        double neighbourPhi = neighbourUnknown >= 0 ? phi[neighbourUnknown] : 0.0;
        return faceMu[index] * (faceHsDot[index]
                - (neighbourPhi - phi[unknown]) * faceInverseDistance[index])
                + EmConstants.MU_0 * faceMDot[index];
    }

    private boolean updateMuFromField(double[] magneticField) {
        double largestChange = 0.0;
        boolean changed = false;
        for (int unknown = 0; unknown < unknownCount; unknown++) {
            int cell = unknownToCell[unknown];
            VoxelFieldProblem.Material material = materials[cellMaterial[cell]];
            if (!(material.saturationTesla() > 0.0)) {
                continue;
            }
            double hx = magneticField[unknown * 3];
            double hy = magneticField[unknown * 3 + 1];
            double hz = magneticField[unknown * 3 + 2];
            double magnitude = Math.sqrt(hx * hx + hy * hy + hz * hz);
            double limit = EmConstants.MU_0 * material.muRelative();
            double target = limit;
            if (magnitude > 1.0e-9) {
                target = Math.min(limit, material.saturationTesla() / magnitude);
            }
            if (!(target >= EmConstants.MU_0)) {
                target = EmConstants.MU_0;
            }
            double current = cellMu[cell];
            double updated = 0.5 * current + 0.5 * target;
            double change = Math.abs(updated - current) / Math.max(current, 1.0e-30);
            if (change > 1.0e-3) {
                changed = true;
            }
            largestChange = Math.max(largestChange, change);
            cellMu[cell] = updated;
        }
        return changed && largestChange > 0.02;
    }

    private CgOutcome conjugateGradient(double[] phi, double tolerance, int maxIterations) {
        int count = unknownCount;
        double[] residual = new double[count];
        double[] preconditioned = new double[count];
        double[] direction = new double[count];
        double[] product = new double[count];
        multiply(phi, product);
        double rhsNorm = 0.0;
        for (int i = 0; i < count; i++) {
            residual[i] = rhs[i] - product[i];
            rhsNorm += rhs[i] * rhs[i];
        }
        rhsNorm = Math.sqrt(rhsNorm);
        double relative = rhsNorm > 0.0 ? Math.sqrt(dot(residual, residual)) / rhsNorm : 0.0;
        if (rhsNorm == 0.0 || relative <= tolerance) {
            return new CgOutcome(0, relative, true, true);
        }
        for (int i = 0; i < count; i++) {
            preconditioned[i] = residual[i] / diagonal[i];
            direction[i] = preconditioned[i];
        }
        double rz = dot(residual, preconditioned);
        int iterations = 0;
        for (int iteration = 1; iteration <= maxIterations; iteration++) {
            iterations = iteration;
            multiply(direction, product);
            double pAp = dot(direction, product);
            if (!(pAp > 0.0) || !Double.isFinite(pAp)) {
                return new CgOutcome(iterations, relative, false, false);
            }
            double alpha = rz / pAp;
            for (int i = 0; i < count; i++) {
                phi[i] += alpha * direction[i];
                residual[i] -= alpha * product[i];
            }
            double residualNorm = Math.sqrt(dot(residual, residual));
            relative = rhsNorm > 0.0 ? residualNorm / rhsNorm : 0.0;
            if (!Double.isFinite(relative)) {
                return new CgOutcome(iterations, relative, false, false);
            }
            if (relative <= tolerance) {
                return new CgOutcome(iterations, relative, true, true);
            }
            for (int i = 0; i < count; i++) {
                preconditioned[i] = residual[i] / diagonal[i];
            }
            double rzNext = dot(residual, preconditioned);
            double beta = rzNext / rz;
            rz = rzNext;
            for (int i = 0; i < count; i++) {
                direction[i] = preconditioned[i] + beta * direction[i];
            }
        }
        return new CgOutcome(iterations, relative, false, true);
    }

    private void multiply(double[] vector, double[] out) {
        for (int unknown = 0; unknown < unknownCount; unknown++) {
            double sum = diagonal[unknown] * vector[unknown];
            int base = unknown * 6;
            for (int face = 0; face < 6; face++) {
                int neighbourUnknown = neighbour[base + face];
                if (neighbourUnknown >= 0) {
                    sum -= coefficient[base + face] * vector[neighbourUnknown];
                }
            }
            out[unknown] = sum;
        }
    }

    private static double dot(double[] a, double[] b) {
        double sum = 0.0;
        for (int i = 0; i < a.length; i++) {
            sum += a[i] * b[i];
        }
        return sum;
    }

    public int lastIterations() {
        return lastIterations;
    }

    public double lastResidual() {
        return lastResidual;
    }

    public int lastNonlinearIterations() {
        return lastNonlinearIterations;
    }

    public double[] lastPhi() {
        return lastPhi;
    }

    public int unknownAt(int i, int j, int k) {
        return cellUnknown[grid.index(i, j, k)];
    }

    public int[] cellI() {
        return cellI;
    }

    public int[] cellJ() {
        return cellJ;
    }

    public int[] cellK() {
        return cellK;
    }

    private static final class CgOutcome {

        private final int iterations;
        private final double relative;
        private final boolean converged;
        private final boolean finite;

        CgOutcome(int iterations, double relative, boolean converged, boolean finite) {
            this.iterations = iterations;
            this.relative = relative;
            this.converged = converged;
            this.finite = finite;
        }
    }
}
