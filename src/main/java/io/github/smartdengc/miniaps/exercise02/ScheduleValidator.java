package io.github.smartdengc.miniaps.exercise02;

import java.util.*;

/** 不读取求解器变量，只根据原始工单、设备和时间线核对业务规则。 */
public final class ScheduleValidator {
    private static final double EPS = 1e-6;
    private ScheduleValidator() {}

    public static void validate(List<ParallelMachineMakespan.Job> jobs, List<String> machines,
                                ParallelMachineMakespan.Result result) {
        Map<String, ParallelMachineMakespan.Job> expected = new HashMap<>();
        for (var job : jobs) {
            if (expected.put(job.id(), job) != null) throw new IllegalArgumentException("Duplicate input job");
        }
        Set<String> machineIds = new HashSet<>(machines);
        if (machineIds.size() != machines.size()) throw new IllegalArgumentException("Duplicate input machine");
        if (!result.loads().keySet().equals(machineIds)) throw new IllegalStateException("Invalid machine loads");
        Set<String> seen = new HashSet<>();
        Map<String, List<ParallelMachineMakespan.ScheduledJob>> grouped = new HashMap<>();
        for (String machine : machines) grouped.put(machine, new ArrayList<>());
        for (var task : result.schedule()) {
            var job = expected.get(task.job().id());
            if (job == null || !job.equals(task.job()) || !seen.add(job.id())) {
                throw new IllegalStateException("Unexpected or duplicate scheduled job: " + task.job().id());
            }
            if (!machineIds.contains(task.machine())) throw new IllegalStateException("Invalid machine");
            if (task.start() < 0 || task.end() < task.start() || task.end() - task.start() != job.duration()) {
                throw new IllegalStateException("Invalid duration or time bounds: " + job.id());
            }
            grouped.get(task.machine()).add(task);
        }
        if (seen.size() != expected.size()) throw new IllegalStateException("A required job is missing");

        long makespan = 0;
        for (String machine : machines) {
            var tasks = grouped.get(machine);
            tasks.sort(Comparator.comparingLong(ParallelMachineMakespan.ScheduledJob::start));
            long previousEnd = 0;
            long actualLoad = 0;
            for (var task : tasks) {
                if (task.start() < previousEnd) throw new IllegalStateException("Machine overlap: " + machine);
                previousEnd = task.end();
                actualLoad = Math.addExact(actualLoad, expected.get(task.job().id()).duration());
            }
            double modelLoad = result.loads().get(machine);
            if (!Double.isFinite(modelLoad) || Math.abs(modelLoad - actualLoad) > EPS) {
                throw new IllegalStateException("Incorrect load: " + machine);
            }
            makespan = Math.max(makespan, previousEnd);
        }
        if (!Double.isFinite(result.objective()) || Math.abs(result.objective() - makespan) > EPS) {
            throw new IllegalStateException("Incorrect objective");
        }
    }
}
