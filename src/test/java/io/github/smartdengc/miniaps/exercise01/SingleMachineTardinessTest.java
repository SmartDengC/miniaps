package io.github.smartdengc.miniaps.exercise01;

import com.google.ortools.linearsolver.MPSolver;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SingleMachineTardinessTest {
    private static final double EPS = 1e-6;

    @Test
    void recoversHandCalculatedOptimum() {
        var jobs = SingleMachineTardiness.sampleJobs();
        var result = new SingleMachineTardiness().solve(jobs);
        assertEquals(MPSolver.ResultStatus.OPTIMAL, result.status());
        assertEquals(List.of("B", "A", "C"), result.schedule().stream()
                .map(task -> task.job().id()).toList());
        assertEquals(40, result.objective(), EPS);
        assertEquals(40, result.bestBound(), EPS);
        assertEquals(12, result.variables());
        assertEquals(12, result.constraints());
        assertTask(result.schedule().get(0), 0, 40, 0);
        assertTask(result.schedule().get(1), 40, 70, 10);
        assertTask(result.schedule().get(2), 70, 120, 30);
        assertDoesNotThrow(() -> ScheduleValidator.validate(jobs, result));
    }

    @Test
    void validatorRejectsOverlapEvenWhenDurationsAreCorrect() {
        var jobs = SingleMachineTardiness.sampleJobs();
        var overlapping = List.of(
                new SingleMachineTardiness.ScheduledJob(jobs.get(0), 0, 30, 0),
                new SingleMachineTardiness.ScheduledJob(jobs.get(1), 0, 40, 0),
                new SingleMachineTardiness.ScheduledJob(jobs.get(2), 40, 90, 0));
        var result = new SingleMachineTardiness.Result(MPSolver.ResultStatus.FEASIBLE,
                overlapping, 0, 0, 12, 12, 0, "test");
        var error = assertThrows(IllegalStateException.class,
                () -> ScheduleValidator.validate(jobs, result));
        assertTrue(error.getMessage().contains("overlap"));
    }

    @Test
    void usesInputsRatherThanHardcodedSchedule() {
        var jobs = List.of(new SingleMachineTardiness.Job("A", 30, 30, 3),
                           new SingleMachineTardiness.Job("B", 40, 120, 1),
                           new SingleMachineTardiness.Job("C", 50, 90, 1));
        var result = new SingleMachineTardiness().solve(jobs);
        assertEquals(MPSolver.ResultStatus.OPTIMAL, result.status());
        assertEquals(List.of("A", "C", "B"), result.schedule().stream()
                .map(task -> task.job().id()).toList());
        assertEquals(0, result.objective(), EPS);
    }

    private static void assertTask(SingleMachineTardiness.ScheduledJob task,
                                   double start, double end, double tardiness) {
        assertEquals(start, task.start(), EPS);
        assertEquals(end, task.end(), EPS);
        assertEquals(tardiness, task.tardiness(), EPS);
    }
}
