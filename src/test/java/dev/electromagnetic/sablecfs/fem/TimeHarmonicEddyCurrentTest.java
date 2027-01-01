package dev.electromagnetic.sablecfs.fem;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TimeHarmonicEddyCurrentTest {

    private static AxisymmetricFieldProblem coilProblem() {
        return AxisymmetricFieldProblem.builder()
                .coil(0.4, 0.5, 1000.0, 10.0, 0.0)
                .grid(40, 80)
                .build();
    }

    @Test
    void losslessCoilReactsLikeStaticInductance() {
        final AxisymmetricFieldProblem problem = coilProblem();
        final AxisymmetricFemSolver.Result staticResult = new AxisymmetricFemSolver(problem).solve();
        assertTrue(staticResult.converged());
        final double omega = 2.0 * Math.PI * 1000.0;
        final TimeHarmonicAxisymmetricSolution harmonic =
                new TimeHarmonicAxisymmetricSolver(problem, 1000.0).solve();
        System.out.printf("PROBE harmonic_lossless converged=%s iterations=%d residual=%.3e%n",
                harmonic.converged(), harmonic.iterations(), harmonic.residual());
        final Complex impedance = harmonic.complexImpedance(10.0);
        final double expectedReactance = omega * staticResult.solution().inductanceHenries(10.0);
        System.out.printf("PROBE harmonic_Z=(%.8e,%.8e) expected_X=%.8e loss=%.3e S=(%.3e,%.3e)%n",
                impedance.real(), impedance.imaginary(), expectedReactance,
                harmonic.eddyLossWatts(), harmonic.complexPower().real(), harmonic.complexPower().imaginary());
        assertTrue(harmonic.converged());
        assertEquals(0.0, impedance.real(), Math.abs(expectedReactance) * 1.0e-5);
        assertEquals(expectedReactance, impedance.imaginary(), Math.abs(expectedReactance) * 1.0e-5);
        assertEquals(0.0, harmonic.eddyLossWatts(), 1.0e-12);
    }

    @Test
    void conductingCoreProducesLossAndMatchesComplexPower() {
        final AxisymmetricFieldProblem problem = AxisymmetricFieldProblem.builder()
                .coil(0.4, 0.5, 1000.0, 10.0, 0.0)
                .conductor(0.0, 0.2, -0.4, 0.4, 1.0e5)
                .grid(48, 96)
                .build();
        final TimeHarmonicAxisymmetricSolution solution =
                new TimeHarmonicAxisymmetricSolver(problem, 100.0).solve();
        final Complex impedance = solution.complexImpedance(10.0);
        System.out.printf("PROBE harmonic_core converged=%s iterations=%d residual=%.3e loss=%.6e S=(%.6e,%.6e) Z=(%.6e,%.6e)%n",
                solution.converged(), solution.iterations(), solution.residual(),
                solution.eddyLossWatts(), solution.complexPower().real(),
                solution.complexPower().imaginary(), impedance.real(), impedance.imaginary());
        assertTrue(solution.converged());
        assertTrue(solution.eddyLossWatts() > 0.0);
        assertEquals(solution.eddyLossWatts(), solution.complexPower().real(),
                Math.abs(solution.eddyLossWatts()) * 1.0e-5 + 1.0e-15);
        assertEquals(2.0 * solution.eddyLossWatts() / 100.0, impedance.real(),
                Math.abs(impedance.real()) * 1.0e-5 + 1.0e-15);
    }

    @Test
    void inducedElectricFieldIsAzimuthalAndJouleLossScalesWithOmegaSquared() {
        final AxisymmetricFieldProblem problem = AxisymmetricFieldProblem.builder()
                .coil(0.4, 0.5, 1000.0, 10.0, 0.0)
                .conductor(0.0, 0.2, -0.4, 0.4, 1.0e5)
                .grid(48, 96)
                .build();
        final TimeHarmonicAxisymmetricSolution low =
                new TimeHarmonicAxisymmetricSolver(problem, 5.0).solve();
        final TimeHarmonicAxisymmetricSolution high =
                new TimeHarmonicAxisymmetricSolver(problem, 10.0).solve();
        assertTrue(low.converged());
        assertTrue(high.converged());
        final Complex[] e = new Complex[3];
        final Complex[] j = new Complex[3];
        high.sampleE(0.1, 0.0, 0.0, e);
        high.sampleJEddy(0.1, 0.0, 0.0, j);
        final double ratio = high.eddyLossWatts() / low.eddyLossWatts();
        System.out.printf("PROBE harmonic_fields loss_ratio_10_5Hz=%.6f E=(%s,%s,%s) J_y/E_y=(%s)%n",
                ratio, e[0], e[1], e[2],
                j[1].real() / e[1].real() + "i" + j[1].imaginary() / e[1].imaginary());
        assertTrue(j[0].abs() < j[1].abs() * 1.0e-9);
        assertTrue(j[2].abs() < j[1].abs() * 1.0e-9);
        assertTrue(e[1].abs() > 1.0e-2);
        assertEquals(1.0e5, j[1].real() / e[1].real(), 1.0e-5);
        assertEquals(1.0e5, j[1].imaginary() / e[1].imaginary(), 1.0e-5);
        assertEquals(4.0, ratio, 4.0 * 2.0e-2);
    }

    @Test
    void finiteConductivityHasPositiveResistanceAndFiniteInductance() {
        final AxisymmetricFieldProblem air = coilProblem();
        final AxisymmetricFieldProblem conductor = AxisymmetricFieldProblem.builder()
                .coil(0.4, 0.5, 1000.0, 10.0, 0.0)
                .conductor(0.0, 0.2, -0.4, 0.4, 1.0e5)
                .grid(40, 80)
                .build();
        final TimeHarmonicAxisymmetricSolution airSolution =
                new TimeHarmonicAxisymmetricSolver(air, 100.0).solve();
        final TimeHarmonicAxisymmetricSolution loaded =
                new TimeHarmonicAxisymmetricSolver(conductor, 100.0).solve();
        assertTrue(airSolution.converged());
        assertTrue(loaded.converged());
        final Complex zAir = airSolution.complexImpedance(10.0);
        final Complex zLoaded = loaded.complexImpedance(10.0);
        System.out.printf("PROBE harmonic_Z air=(%.4e,%.4e) loaded=(%.4e,%.4e)%n",
                zAir.real(), zAir.imaginary(), zLoaded.real(), zLoaded.imaginary());
        assertTrue(zLoaded.real() > 0.0);
        assertTrue(zLoaded.imaginary() > 0.0);
        assertTrue(zLoaded.imaginary() < zAir.imaginary());
        assertTrue(zLoaded.real() < zLoaded.imaginary() * 0.2);
    }

    @Test
    void highFrequencyEddyCurrentsShieldTheCoreCentre() {
        final AxisymmetricFieldProblem air = AxisymmetricFieldProblem.builder()
                .coil(0.4, 0.5, 1000.0, 10.0, 0.0)
                .grid(48, 96)
                .build();
        final AxisymmetricFieldProblem core = AxisymmetricFieldProblem.builder()
                .coil(0.4, 0.5, 1000.0, 10.0, 0.0)
                .conductor(0.0, 0.2, -0.4, 0.4, 1.0e5)
                .grid(48, 96)
                .build();
        final TimeHarmonicAxisymmetricSolution airSolution =
                new TimeHarmonicAxisymmetricSolver(air, 1000.0).solve();
        final TimeHarmonicAxisymmetricSolution coreSolution =
                new TimeHarmonicAxisymmetricSolver(core, 1000.0).solve();
        final Complex[] airB = new Complex[3];
        final Complex[] coreB = new Complex[3];
        airSolution.sampleB(0.0, 0.0, 0.0, airB);
        coreSolution.sampleB(0.0, 0.0, 0.0, coreB);
        System.out.printf("PROBE harmonic_shielding converged=%s/%s Bz_air=%.8f Bz_core=%.8f ratio=%.6f%n",
                airSolution.converged(), coreSolution.converged(), airB[2].abs(), coreB[2].abs(),
                coreB[2].abs() / airB[2].abs());
        assertTrue(airSolution.converged());
        assertTrue(coreSolution.converged());
        assertTrue(coreB[2].abs() < airB[2].abs() * 0.9);
    }

    @Test
    void harmonicFieldViewExposesPhaseResolvedRealFieldsAndInducedE() {
        final AxisymmetricFieldProblem problem = AxisymmetricFieldProblem.builder()
                .coil(0.4, 0.5, 1000.0, 10.0, 0.0)
                .conductor(0.0, 0.2, -0.4, 0.4, 1.0e5)
                .grid(48, 96)
                .build();
        final TimeHarmonicAxisymmetricSolution harmonic =
                new TimeHarmonicAxisymmetricSolver(problem, 100.0).solve();
        final double theta = 0.7;
        final TimeHarmonicFieldView view = new TimeHarmonicFieldView(harmonic, theta);
        final Complex[] bPhasor = new Complex[3];
        final Complex[] ePhasor = new Complex[3];
        final double[] b = new double[3];
        final double[] e = new double[3];
        final double[] induced = new double[3];
        harmonic.sampleB(0.1, 0.0, 0.0, bPhasor);
        harmonic.sampleE(0.1, 0.0, 0.0, ePhasor);
        view.sampleB(0.1, 0.0, 0.0, b);
        view.sampleE(0.1, 0.0, 0.0, e);
        view.sampleInducedE(0.1, 0.0, 0.0, induced);
        for (int i = 0; i < 3; i++) {
            assertEquals(bPhasor[i].real() * Math.cos(theta) - bPhasor[i].imaginary() * Math.sin(theta),
                    b[i], 1.0e-12);
            assertEquals(ePhasor[i].real() * Math.cos(theta) - ePhasor[i].imaginary() * Math.sin(theta),
                    e[i], 1.0e-12);
            assertEquals(e[i], induced[i], 1.0e-12);
        }
        assertTrue(view.covers(0.1, 0.0, 0.0));
        assertTrue(view.energyJoules() > 0.0);
        assertTrue(view.version() > 0L);
        System.out.printf("PROBE harmonic_view energy=%.6e B_y=%.6e E_y=%.6e%n",
                view.energyJoules(), b[1], e[1]);
    }
}
