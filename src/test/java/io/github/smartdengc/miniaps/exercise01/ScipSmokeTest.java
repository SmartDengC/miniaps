package io.github.smartdengc.miniaps.exercise01;

import com.google.ortools.Loader;
import com.google.ortools.linearsolver.MPSolver;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ScipSmokeTest {
    @Test
    void solvesSmallIntegerLinearProgram() {
        Loader.loadNativeLibraries();
        MPSolver solver = MPSolver.createSolver("SCIP");
        assertNotNull(solver, "SCIP native backend must be available");
        try {
            // max x, subject to 2*x <= 5, x >= 0 and integer.
            var x = solver.makeIntVar(0, 10, "x");
            var constraint = solver.makeConstraint(0, 5);
            constraint.setCoefficient(x, 2);
            solver.objective().setCoefficient(x, 1);
            solver.objective().setMaximization();
            assertEquals(MPSolver.ResultStatus.OPTIMAL, solver.solve());
            assertEquals(2, x.solutionValue(), 1e-6);
        } finally {
            solver.delete();
        }
    }
}
