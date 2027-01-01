package dev.electromagnetic.sablecfs.fem;

import java.util.Arrays;

/**
 * Time-harmonic magnetic vector-potential formulation (Weyl gauge, OpenCFS A formulation):
 * curl(nu curl A) + j omega sigma A = J_imp, with A = A_phi(r,z) e_phi.
 *
 * The nodal A_phi approximation is the axisymmetric edge-element equivalent. The
 * real block system (2N unknowns) is solved with BiCGSTAB and a 2x2 Jacobi preconditioner.
 */
public final class TimeHarmonicAxisymmetricSolver {
    public static final double DEFAULT_TOLERANCE = 1.0e-8;
    public static final int DEFAULT_MAX_ITERATIONS = 6000;
    private static final double[] GAUSS2 = {-0.5773502691896258, 0.5773502691896258};

    private final AxisymmetricFieldProblem problem;
    private final double frequencyHz;
    private final double omega;
    private final double[] radial;
    private final double[] axial;
    private final int radialCount;
    private final int axialCount;
    private final int[][] index;
    private final int unknownCount;
    private final int cellCount;
    private final double[] cellStiffness;
    private final double[] cellMass;
    private final int[][] cellNodes;
    private final double[] diagonalK;
    private final double[] diagonalM;
    private final double[] rhs;

    public TimeHarmonicAxisymmetricSolver(final AxisymmetricFieldProblem problem,
                                          final double frequencyHz) {
        if (problem == null) {
            throw new IllegalArgumentException("problem must not be null");
        }
        if (!(frequencyHz >= 0.0) || !Double.isFinite(frequencyHz)) {
            throw new IllegalArgumentException("frequency must be finite and non negative");
        }
        this.problem = problem;
        this.frequencyHz = frequencyHz;
        this.omega = 2.0 * Math.PI * frequencyHz;
        this.radial = AxisymmetricFemSolver.buildRadial(problem);
        this.axial = AxisymmetricFemSolver.buildAxial(problem);
        this.radialCount = radial.length;
        this.axialCount = axial.length;
        this.index = new int[radialCount][axialCount];
        int counter = 0;
        for (int i = 0; i < radialCount; i++) {
            for (int j = 0; j < axialCount; j++) {
                index[i][j] = (i == 0 || i == radialCount - 1
                        || j == 0 || j == axialCount - 1) ? -1 : counter++;
            }
        }
        this.unknownCount = counter;
        this.cellCount = (radialCount - 1) * (axialCount - 1);
        this.cellStiffness = new double[cellCount * 16];
        this.cellMass = new double[cellCount * 16];
        this.cellNodes = new int[cellCount][4];
        this.diagonalK = new double[unknownCount];
        this.diagonalM = new double[unknownCount];
        assembleCells();
        this.rhs = assembleSource();
    }

    public AxisymmetricFieldProblem problem() {
        return problem;
    }

    public double frequencyHz() {
        return frequencyHz;
    }

    public double omega() {
        return omega;
    }

    public int unknownCount() {
        return unknownCount;
    }

    public TimeHarmonicAxisymmetricSolution solve() {
        return solve(DEFAULT_TOLERANCE, DEFAULT_MAX_ITERATIONS);
    }

    public TimeHarmonicAxisymmetricSolution solve(final double tolerance, final int maxIterations) {
        final int size = unknownCount * 2;
        final double[] b = new double[size];
        System.arraycopy(rhs, 0, b, 0, unknownCount);
        final double[] x = new double[size];
        final double[] r = b.clone();
        final double[] rhat = b.clone();
        final double[] p = new double[size];
        final double[] v = new double[size];
        final double[] s = new double[size];
        final double[] t = new double[size];
        final double[] phat = new double[size];
        final double[] shat = new double[size];
        final double rhsNorm = norm(b);
        final double target = tolerance * Math.max(rhsNorm, 1.0e-300);
        double residual = 1.0;
        boolean converged = false;
        int iterations = 0;
        if (rhsNorm == 0.0) {
            converged = true;
            residual = 0.0;
        } else {
            double rhoOld = 1.0;
            double alpha = 1.0;
            double omegaStep = 1.0;
            for (int iteration = 1; iteration <= maxIterations; iteration++) {
                iterations = iteration;
                final double rho = dot(rhat, r);
                if (!(Math.abs(rho) > 1.0e-300) || !Double.isFinite(rho)) {
                    break;
                }
                if (iteration == 1) {
                    System.arraycopy(r, 0, p, 0, size);
                } else {
                    if (!(Math.abs(omegaStep) > 1.0e-300)) {
                        break;
                    }
                    final double beta = (rho / rhoOld) * (alpha / omegaStep);
                    for (int i = 0; i < size; i++) {
                        p[i] = r[i] + beta * (p[i] - omegaStep * v[i]);
                    }
                }
                precondition(p, phat);
                apply(phat, v);
                final double denominator = dot(rhat, v);
                if (!(Math.abs(denominator) > 1.0e-300) || !Double.isFinite(denominator)) {
                    break;
                }
                alpha = rho / denominator;
                for (int i = 0; i < size; i++) {
                    s[i] = r[i] - alpha * v[i];
                }
                if (norm(s) <= target) {
                    for (int i = 0; i < size; i++) {
                        x[i] += alpha * phat[i];
                    }
                    System.arraycopy(s, 0, r, 0, size);
                    converged = true;
                    break;
                }
                precondition(s, shat);
                apply(shat, t);
                final double tt = dot(t, t);
                if (!(tt > 1.0e-300) || !Double.isFinite(tt)) {
                    break;
                }
                omegaStep = dot(t, s) / tt;
                if (!Double.isFinite(omegaStep)) {
                    break;
                }
                for (int i = 0; i < size; i++) {
                    x[i] += alpha * phat[i] + omegaStep * shat[i];
                    r[i] = s[i] - omegaStep * t[i];
                }
                residual = norm(r) / rhsNorm;
                if (residual <= tolerance) {
                    converged = true;
                    break;
                }
                rhoOld = rho;
            }
        }
        if (converged) {
            residual = Math.max(0.0, norm(r) / Math.max(rhsNorm, 1.0e-300));
        }
        return buildSolution(x, converged, iterations, residual);
    }

    private void assembleCells() {
        for (int i = 0; i < radialCount - 1; i++) {
            final double r0 = radial[i];
            final double r1 = radial[i + 1];
            for (int j = 0; j < axialCount - 1; j++) {
                final double z0 = axial[j];
                final double z1 = axial[j + 1];
                final int cell = i * (axialCount - 1) + j;
                final int[] nodes = {
                        index[i][j], index[i + 1][j], index[i + 1][j + 1], index[i][j + 1]
                };
                cellNodes[cell] = nodes;
                final double rCentre = 0.5 * (r0 + r1);
                final double zCentre = 0.5 * (z0 + z1);
                final double mu = EmConstants.MU_0 * problem.relativePermeability(rCentre, zCentre);
                final double sigma = problem.conductivity(rCentre, zCentre);
                final int base = cell * 16;
                for (final double xg : GAUSS2) {
                    for (final double yg : GAUSS2) {
                        final double r = 0.5 * (r0 + r1) + 0.5 * (r1 - r0) * xg;
                        final double z = 0.5 * (z0 + z1) + 0.5 * (z1 - z0) * yg;
                        final double xi = (r - r0) / (r1 - r0);
                        final double eta = (z - z0) / (z1 - z0);
                        final double n0 = (1.0 - xi) * (1.0 - eta);
                        final double n1 = xi * (1.0 - eta);
                        final double n2 = xi * eta;
                        final double n3 = (1.0 - xi) * eta;
                        final double nr0 = -(1.0 - eta) / (r1 - r0);
                        final double nr1 = (1.0 - eta) / (r1 - r0);
                        final double nr2 = eta / (r1 - r0);
                        final double nr3 = -eta / (r1 - r0);
                        final double nz0 = -(1.0 - xi) / (z1 - z0);
                        final double nz1 = -xi / (z1 - z0);
                        final double nz2 = xi / (z1 - z0);
                        final double nz3 = (1.0 - xi) / (z1 - z0);
                        final double[] n = {n0, n1, n2, n3};
                        final double[] nr = {nr0, nr1, nr2, nr3};
                        final double[] nz = {nz0, nz1, nz2, nz3};
                        final double scaleK = 0.25 * (r1 - r0) * (z1 - z0) / mu;
                        final double scaleM = 0.25 * (r1 - r0) * (z1 - z0) * sigma;
                        for (int a = 0; a < 4; a++) {
                            for (int b = 0; b < 4; b++) {
                                cellStiffness[base + a * 4 + b] += scaleK * (
                                        r * nz[a] * nz[b] + n[a] * n[b] / r
                                                + n[a] * nr[b] + nr[a] * n[b]
                                                + r * nr[a] * nr[b]);
                                cellMass[base + a * 4 + b] += scaleM * r * n[a] * n[b];
                            }
                        }
                    }
                }
                for (int a = 0; a < 4; a++) {
                    if (nodes[a] >= 0) {
                        diagonalK[nodes[a]] += cellStiffness[base + a * 4 + a];
                        diagonalM[nodes[a]] += cellMass[base + a * 4 + a];
                    }
                }
            }
        }
    }

    private double[] assembleSource() {
        final double[] result = new double[unknownCount];
        for (final AxisymmetricFieldProblem.Sheet sheet : problem.sheets()) {
            final int i = locate(radial, sheet.radius());
            if (i < 0 || Math.abs(radial[i] - sheet.radius()) > 1.0e-10 * Math.max(1.0, sheet.radius())) {
                throw new IllegalStateException("current sheet radius is not a grid node");
            }
            for (int j = 0; j < axialCount - 1; j++) {
                final double low = Math.max(axial[j], sheet.zMin());
                final double high = Math.min(axial[j + 1], sheet.zMax());
                if (!(high > low)) {
                    continue;
                }
                final double weight = 0.5 * sheet.surfaceCurrent() * sheet.radius() * (high - low);
                for (final int node : new int[]{index[i][j], index[i][j + 1]}) {
                    if (node >= 0) {
                        result[node] += weight;
                    }
                }
            }
        }
        return result;
    }

    private void apply(final double[] vector, final double[] out) {
        Arrays.fill(out, 0.0);
        final int n = unknownCount;
        for (int cell = 0; cell < cellCount; cell++) {
            final int[] nodes = cellNodes[cell];
            final double[] xr = new double[4];
            final double[] xi = new double[4];
            for (int a = 0; a < 4; a++) {
                if (nodes[a] >= 0) {
                    xr[a] = vector[nodes[a]];
                    xi[a] = vector[n + nodes[a]];
                }
            }
            final int base = cell * 16;
            for (int a = 0; a < 4; a++) {
                final int row = nodes[a];
                if (row < 0) {
                    continue;
                }
                double real = 0.0;
                double imaginary = 0.0;
                for (int b = 0; b < 4; b++) {
                    final double k = cellStiffness[base + a * 4 + b];
                    final double m = cellMass[base + a * 4 + b];
                    real += k * xr[b] - omega * m * xi[b];
                    imaginary += k * xi[b] + omega * m * xr[b];
                }
                out[row] += real;
                out[n + row] += imaginary;
            }
        }
    }

    private void precondition(final double[] input, final double[] out) {
        final int n = unknownCount;
        for (int i = 0; i < n; i++) {
            final double a = diagonalK[i];
            final double b = omega * diagonalM[i];
            final double denominator = a * a + b * b;
            if (denominator > 0.0) {
                out[i] = (a * input[i] + b * input[n + i]) / denominator;
                out[n + i] = (-b * input[i] + a * input[n + i]) / denominator;
            } else {
                out[i] = input[i];
                out[n + i] = input[n + i];
            }
        }
    }

    private TimeHarmonicAxisymmetricSolution buildSolution(final double[] x,
                                                            final boolean converged,
                                                            final int iterations,
                                                            final double residual) {
        final int nodeCount = radialCount * axialCount;
        final double[] ar = new double[nodeCount];
        final double[] ai = new double[nodeCount];
        for (int i = 0; i < radialCount; i++) {
            for (int j = 0; j < axialCount; j++) {
                final int unknown = index[i][j];
                if (unknown >= 0) {
                    final int node = i * axialCount + j;
                    ar[node] = x[unknown];
                    ai[node] = x[unknownCount + unknown];
                }
            }
        }
        Complex fDotA = Complex.ZERO;
        for (int i = 0; i < unknownCount; i++) {
            fDotA = fDotA.add(new Complex(rhs[i] * x[i], rhs[i] * x[unknownCount + i]));
        }
        double mNorm = 0.0;
        double kNorm = 0.0;
        for (int cell = 0; cell < cellCount; cell++) {
            final int i = cell / (axialCount - 1);
            final int j = cell % (axialCount - 1);
            final int[] fullNodes = {
                    i * axialCount + j,
                    (i + 1) * axialCount + j,
                    (i + 1) * axialCount + j + 1,
                    i * axialCount + j + 1
            };
            final double[] arLocal = new double[4];
            final double[] aiLocal = new double[4];
            for (int a = 0; a < 4; a++) {
                arLocal[a] = ar[fullNodes[a]];
                aiLocal[a] = ai[fullNodes[a]];
            }
            final int base = cell * 16;
            for (int a = 0; a < 4; a++) {
                for (int b = 0; b < 4; b++) {
                    final double m = cellMass[base + a * 4 + b];
                    final double k = cellStiffness[base + a * 4 + b];
                    mNorm += m * (arLocal[a] * arLocal[b] + aiLocal[a] * aiLocal[b]);
                    kNorm += k * (arLocal[a] * arLocal[b] + aiLocal[a] * aiLocal[b]);
                }
            }
        }
        final double eddyLoss = 0.5 * omega * omega * 2.0 * Math.PI * mNorm;
        final double averageMagneticEnergy = 0.25 * 2.0 * Math.PI * kNorm;
        final Complex complexPower = new Complex(0.0, 0.5 * omega).multiply(fDotA.scale(2.0 * Math.PI));
        return new TimeHarmonicAxisymmetricSolution(problem, radial, axial, ar, ai,
                frequencyHz, omega, eddyLoss, averageMagneticEnergy, complexPower,
                converged, iterations, residual);
    }

    private static double dot(final double[] a, final double[] b) {
        double sum = 0.0;
        for (int i = 0; i < a.length; i++) {
            sum += a[i] * b[i];
        }
        return sum;
    }

    private static double norm(final double[] a) {
        return Math.sqrt(dot(a, a));
    }

    private static int locate(final double[] grid, final double value) {
        if (value < grid[0] || value > grid[grid.length - 1]) {
            return -1;
        }
        double bestDistance = Double.MAX_VALUE;
        int bestIndex = -1;
        for (int i = 0; i < grid.length; i++) {
            final double distance = Math.abs(grid[i] - value);
            if (distance < bestDistance) {
                bestDistance = distance;
                bestIndex = i;
            }
        }
        return bestIndex;
    }
}
