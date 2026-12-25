package dev.electromagnetic.sablecfs.fem;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AxisymmetricFemSolverTest {

    private static AxisymmetricFemSolver.Result solveGame() {
        AxisymmetricFieldProblem problem = AxisymmetricFieldProblem.builder()
                .coil(0.4, 0.5, 1000.0, 10.0, 0.0)
                .build();
        return new AxisymmetricFemSolver(problem).solve();
    }

    @Test
    void axisFieldMatchesThinSheetAnalytic() {
        AxisymmetricFemSolver.Result result = solveGame();
        assertTrue(result.converged());
        assertNotNull(result.solution());
        double expected = EmConstants.MU_0 * 1000.0 * 10.0
                / (2.0 * Math.sqrt(0.4 * 0.4 + 0.5 * 0.5));
        double[] sample = new double[3];
        result.solution().sampleB(0.0, 0.0, 0.0, sample);
        assertEquals(expected, sample[2], expected * 0.02);
    }

    @Test
    void energyAndInductanceArePositive() {
        AxisymmetricFemSolver.Result result = solveGame();
        AxisymmetricFemSolution solution = result.solution();
        assertTrue(solution.energyJoules() > 0.0);
        double inductance = solution.inductanceHenries(10.0);
        assertEquals(0.46, inductance, 0.05);
    }

    @Test
    void currentScalingWarmStartsExactly() {
        AxisymmetricFieldProblem problem = AxisymmetricFieldProblem.builder()
                .coil(0.4, 0.5, 1000.0, 10.0, 0.0)
                .build();
        AxisymmetricFemSolver solver = new AxisymmetricFemSolver(problem);
        AxisymmetricFemSolver.Result cold = solver.solve();
        assertTrue(cold.converged());
        double[] coldField = new double[3];
        cold.solution().sampleB(0.0, 0.0, 0.0, coldField);
        solver.setCurrentScale(0.5);
        AxisymmetricFemSolver.Result warm = solver.solve();
        assertTrue(warm.converged());
        double[] warmField = new double[3];
        warm.solution().sampleB(0.0, 0.0, 0.0, warmField);
        assertEquals(0.5 * coldField[2], warmField[2], Math.abs(coldField[2]) * 1.0e-9);
        assertTrue(warm.iterations() * 5 <= Math.max(1, cold.iterations()));
        assertEquals(warm.iterations(), solver.lastIterations());
    }

    @Test
    void meshRefinementConverges() {
        AxisymmetricFieldProblem coarse = AxisymmetricFieldProblem.builder()
                .coil(0.4, 0.5, 1000.0, 10.0, 0.0)
                .grid(40, 80)
                .build();
        AxisymmetricFieldProblem fine = AxisymmetricFieldProblem.builder()
                .coil(0.4, 0.5, 1000.0, 10.0, 0.0)
                .grid(80, 160)
                .build();
        AxisymmetricFemSolution coarseSolution = new AxisymmetricFemSolver(coarse).solve().solution();
        AxisymmetricFemSolution fineSolution = new AxisymmetricFemSolver(fine).solve().solution();
        double[] coarseField = new double[3];
        double[] fineField = new double[3];
        coarseSolution.sampleB(0.2, 0.0, 0.0, coarseField);
        fineSolution.sampleB(0.2, 0.0, 0.0, fineField);
        assertEquals(fineField[2], coarseField[2], Math.abs(fineField[2]) * 0.03);
    }
}
