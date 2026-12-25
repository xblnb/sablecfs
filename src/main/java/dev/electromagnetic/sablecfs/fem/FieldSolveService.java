package dev.electromagnetic.sablecfs.fem;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public final class FieldSolveService {

    public static final class Stats {

        private final long version;
        private final int nodes;
        private final int iterations;
        private final long solveNanos;
        private final boolean converged;
        private final double residual;
        private final int tier;
        private final int nonlinearIterations;
        private final boolean fallback;

        Stats(long version, int nodes, int iterations, long solveNanos, boolean converged, double residual,
              int tier, int nonlinearIterations, boolean fallback) {
            this.version = version;
            this.nodes = nodes;
            this.iterations = iterations;
            this.solveNanos = solveNanos;
            this.converged = converged;
            this.residual = residual;
            this.tier = tier;
            this.nonlinearIterations = nonlinearIterations;
            this.fallback = fallback;
        }

        public long version() {
            return version;
        }

        public int nodes() {
            return nodes;
        }

        public int iterations() {
            return iterations;
        }

        public long solveNanos() {
            return solveNanos;
        }

        public boolean converged() {
            return converged;
        }

        public double residual() {
            return residual;
        }

        public int tier() {
            return tier;
        }

        public int nonlinearIterations() {
            return nonlinearIterations;
        }

        public boolean fallback() {
            return fallback;
        }
    }

    private final ExecutorService executor;
    private final AtomicBoolean pending;
    private final AtomicLong accepted;
    private volatile AxisymmetricFieldProblem axisymmetricProblem;
    private volatile VoxelFieldProblem voxelProblem;
    private volatile FieldSolution current;
    private volatile FieldSolution fallback;
    private volatile Stats lastStats;
    private volatile int fallbackCount;

    public FieldSolveService(FieldSolution initial) {
        this.current = initial;
        this.fallback = initial;
        this.pending = new AtomicBoolean();
        this.accepted = new AtomicLong(initial == null ? 0L : initial.version());
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "em-field-solve");
            thread.setDaemon(true);
            return thread;
        });
    }

    public FieldSolution current() {
        return current;
    }

    public FieldSolution fallback() {
        return fallback;
    }

    public int fallbackCount() {
        return fallbackCount;
    }

    public Stats lastStats() {
        return lastStats;
    }

    public void setFallback(FieldSolution solution) {
        this.fallback = solution;
        if (current == null) {
            this.current = solution;
        }
    }

    public void submitAxisymmetric(AxisymmetricFieldProblem problem) {
        this.axisymmetricProblem = problem;
        this.voxelProblem = null;
        pending.set(true);
        ensureWorker();
    }

    public void submitVoxel(VoxelFieldProblem problem) {
        this.voxelProblem = problem;
        this.axisymmetricProblem = null;
        pending.set(true);
        ensureWorker();
    }

    private void ensureWorker() {
        executor.execute(this::drain);
    }

    private void drain() {
        while (pending.compareAndSet(true, false)) {
            VoxelFieldProblem voxel = voxelProblem;
            AxisymmetricFieldProblem axisymmetric = axisymmetricProblem;
            try {
                if (axisymmetric != null) {
                    AxisymmetricFemSolver solver = new AxisymmetricFemSolver(axisymmetric);
                    AxisymmetricFemSolver.Result result = solver.solve();
                    if (result.converged() && result.solution() != null) {
                        publish(result.solution(), new Stats(result.solution().version(), result.nodes(),
                                result.iterations(), result.solveNanos(), true, result.residual(), 0, 1, false));
                    } else {
                        fallbackCount++;
                        publishFallback(new Stats(accepted.get(), result.nodes(), result.iterations(),
                                result.solveNanos(), false, result.residual(), 0, 1, true));
                    }
                } else if (voxel != null) {
                    VoxelFemSolver solver = new VoxelFemSolver(voxel);
                    VoxelFemSolver.Result result = solver.solve();
                    if (result.converged() && result.solution() != null) {
                        publish(result.solution(), new Stats(result.solution().version(), result.unknownCount(),
                                result.iterations(), result.solveNanos(), true, result.residual(), 1,
                                result.nonlinearIterations(), false));
                    } else {
                        fallbackCount++;
                        publishFallback(new Stats(accepted.get(), result.unknownCount(), result.iterations(),
                                result.solveNanos(), false, result.residual(), 1,
                                result.nonlinearIterations(), true));
                    }
                }
            } catch (RuntimeException error) {
                fallbackCount++;
                publishFallback(new Stats(accepted.get(), 0, 0, 0L, false, Double.NaN, -1, 0, true));
            }
        }
    }

    private void publish(FieldSolution solution, Stats stats) {
        current = solution;
        lastStats = stats;
        accepted.set(solution.version());
    }

    private void publishFallback(Stats stats) {
        FieldSolution previous = fallback;
        if (previous != null) {
            current = previous;
        }
        lastStats = stats;
    }

    public boolean solvePendingNow() {
        boolean solved = false;
        while (pending.compareAndSet(true, false)) {
            VoxelFieldProblem voxel = voxelProblem;
            AxisymmetricFieldProblem axisymmetric = axisymmetricProblem;
            if (axisymmetric != null) {
                AxisymmetricFemSolver solver = new AxisymmetricFemSolver(axisymmetric);
                AxisymmetricFemSolver.Result result = solver.solve();
                if (result.converged() && result.solution() != null) {
                    publish(result.solution(), new Stats(result.solution().version(), result.nodes(),
                            result.iterations(), result.solveNanos(), true, result.residual(), 0, 1, false));
                } else {
                    fallbackCount++;
                    publishFallback(new Stats(accepted.get(), result.nodes(), result.iterations(),
                            result.solveNanos(), false, result.residual(), 0, 1, true));
                }
                solved = true;
            } else if (voxel != null) {
                VoxelFemSolver solver = new VoxelFemSolver(voxel);
                VoxelFemSolver.Result result = solver.solve();
                if (result.converged() && result.solution() != null) {
                    publish(result.solution(), new Stats(result.solution().version(), result.unknownCount(),
                            result.iterations(), result.solveNanos(), true, result.residual(), 1,
                            result.nonlinearIterations(), false));
                } else {
                    fallbackCount++;
                    publishFallback(new Stats(accepted.get(), result.unknownCount(), result.iterations(),
                            result.solveNanos(), false, result.residual(), 1,
                            result.nonlinearIterations(), true));
                }
                solved = true;
            }
        }
        return solved;
    }

    public void shutdown() {
        executor.shutdownNow();
    }
}
