package io.github.smartdengc.miniaps.exercise01;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 使用原始业务参数独立核验排产，而非依赖模型的约束对象。 */
public final class ScheduleValidator {
    private static final double EPS = 1e-6;

    private ScheduleValidator() {}

    public static void validate(List<SingleMachineTardiness.Job> jobs,
                                SingleMachineTardiness.Result result) {
        Map<String, SingleMachineTardiness.Job> expected = new HashMap<>();
        long horizon = 0;
        for (var job : jobs) {
            if (expected.put(job.id(), job) != null) {
                throw new IllegalArgumentException("Duplicate input job: " + job.id());
            }
            horizon = Math.addExact(horizon, job.duration());
        }

        List<SingleMachineTardiness.ScheduledJob> sorted = result.schedule().stream()
                .sorted(Comparator.comparingDouble(SingleMachineTardiness.ScheduledJob::start))
                .toList();
        Set<String> seen = new HashSet<>();
        double previousEnd = 0;
        double weightedTardiness = 0;
        for (var task : sorted) {
            var job = expected.get(task.job().id());
            if (job == null || !job.equals(task.job()) || !seen.add(job.id())) {
                throw new IllegalStateException("Unexpected or duplicate scheduled job: " + task.job().id());
            }
            double start = task.start();
            double end = task.end();
            double tardiness = task.tardiness();
            if (!Double.isFinite(start) || !Double.isFinite(end) || !Double.isFinite(tardiness)) {
                throw new IllegalStateException("Non-finite time: " + job.id());
            }
            if (start < -EPS || end > horizon + EPS || Math.abs(end - start - job.duration()) > EPS) {
                throw new IllegalStateException("Invalid duration or time bounds: " + job.id());
            }
            if (start + EPS < previousEnd) {
                throw new IllegalStateException("Machine overlap: " + job.id());
            }
            double actualTardiness = Math.max(0, end - job.due());
            if (Math.abs(tardiness - actualTardiness) > EPS) {
                throw new IllegalStateException("Incorrect tardiness: " + job.id());
            }
            weightedTardiness += actualTardiness * job.weight();
            previousEnd = end;
        }
        if (seen.size() != expected.size()) {
            throw new IllegalStateException("A required job is missing");
        }
        if (!Double.isFinite(result.objective()) || Math.abs(result.objective() - weightedTardiness) > EPS) {
            throw new IllegalStateException("Incorrect objective");
        }
    }
}
