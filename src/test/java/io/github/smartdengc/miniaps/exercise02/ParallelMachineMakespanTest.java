package io.github.smartdengc.miniaps.exercise02;

import com.google.ortools.linearsolver.MPSolver;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class ParallelMachineMakespanTest {
    private static final double EPS = 1e-6;
    private final List<String> machines = List.of("M1", "M2");

    @Test
    void findsHandCalculatedOptimumWithoutFixingMachineLabels() {
        var jobs = ParallelMachineMakespan.sampleJobs();
        var result = new ParallelMachineMakespan().solve(jobs, machines);
        assertEquals(MPSolver.ResultStatus.OPTIMAL, result.status());
        assertEquals(50, result.objective(), EPS);
        assertEquals(50, result.bestBound(), EPS);
        assertEquals(9, result.variables());
        assertEquals(7, result.constraints());
        assertEquals(Map.of("M1", 50.0, "M2", 50.0), result.loads());
        var groups = result.schedule().stream().collect(Collectors.groupingBy(
                ParallelMachineMakespan.ScheduledJob::machine,
                Collectors.mapping(task -> task.job().id(), Collectors.toSet())));
        assertEquals(Set.of(Set.of("A", "B"), Set.of("C")), Set.copyOf(groups.values()));
        assertDoesNotThrow(() -> ScheduleValidator.validate(jobs, machines, result));
    }

    @Test
    void singleJobMayLeaveOneMachineIdle() {
        var jobs = List.of(new ParallelMachineMakespan.Job("A", 17));
        var result = new ParallelMachineMakespan().solve(jobs, machines);
        assertEquals(17, result.objective(), EPS);
        assertEquals(Set.of(0.0, 17.0), Set.copyOf(result.loads().values()));
        assertDoesNotThrow(() -> ScheduleValidator.validate(jobs, machines, result));
    }

    @Test
    void changedInputUsesActualDurations() {
        var jobs = List.of(new ParallelMachineMakespan.Job("A", 20),
                new ParallelMachineMakespan.Job("B", 30), new ParallelMachineMakespan.Job("C", 60));
        var result = new ParallelMachineMakespan().solve(jobs, machines);
        assertEquals(60, result.objective(), EPS);
        assertEquals(Set.of(50.0, 60.0), Set.copyOf(result.loads().values()));
    }

    @Test
    void rejectsDuplicateJobsAndMachines() {
        var jobs = ParallelMachineMakespan.sampleJobs();
        assertThrows(IllegalArgumentException.class, () -> new ParallelMachineMakespan().solve(List.of(jobs.get(0), jobs.get(0)), machines));
        assertThrows(IllegalArgumentException.class, () -> new ParallelMachineMakespan().solve(jobs, List.of("M1", "M1")));
    }

    @Test
    void independentValidatorRejectsOverlapOnSameMachine() {
        var jobs = ParallelMachineMakespan.sampleJobs();
        var overlap = List.of(new ParallelMachineMakespan.ScheduledJob(jobs.get(0), "M1", 0, 20),
                new ParallelMachineMakespan.ScheduledJob(jobs.get(1), "M1", 10, 40),
                new ParallelMachineMakespan.ScheduledJob(jobs.get(2), "M2", 0, 50));
        var result = new ParallelMachineMakespan.Result(MPSolver.ResultStatus.FEASIBLE, overlap,
                Map.of("M1", 50.0, "M2", 50.0), 50, 50, 9, 7, 0, "test");
        assertTrue(assertThrows(IllegalStateException.class, () -> ScheduleValidator.validate(jobs, machines, result)).getMessage().contains("overlap"));
    }

    @Test
    void independentValidatorRejectsFalseObjectiveAndWrongJob() {
        var jobs = ParallelMachineMakespan.sampleJobs();
        var result = new ParallelMachineMakespan().solve(jobs, machines);
        var wrongObjective = new ParallelMachineMakespan.Result(result.status(), result.schedule(), result.loads(),
                49, 49, result.variables(), result.constraints(), 0, "test");
        assertThrows(IllegalStateException.class, () -> ScheduleValidator.validate(jobs, machines, wrongObjective));
        var substituted = List.of(new ParallelMachineMakespan.ScheduledJob(jobs.get(0), "M1", 0, 20),
                new ParallelMachineMakespan.ScheduledJob(jobs.get(0), "M1", 20, 40),
                new ParallelMachineMakespan.ScheduledJob(jobs.get(2), "M2", 0, 50));
        var invalid = new ParallelMachineMakespan.Result(result.status(), substituted, result.loads(), 50, 50, 9, 7, 0, "test");
        assertThrows(IllegalStateException.class, () -> ScheduleValidator.validate(jobs, machines, invalid));
    }
}
