package io.github.smartdengc.miniaps.exercise02;

import com.google.ortools.Loader;
import com.google.ortools.linearsolver.*;
import java.util.*;

/** 练习 02：相同并行机的最晚完工时刻最小化（MILP / SCIP）。 */
public final class ParallelMachineMakespan {
    private static final double EPS = 1e-6;

    public record Job(String id, int duration) {
        public Job {
            if (id == null || id.isBlank() || duration <= 0) {
                throw new IllegalArgumentException("Invalid job: " + id);
            }
        }
    }

    public record ScheduledJob(Job job, String machine, long start, long end) {}

    public record Result(MPSolver.ResultStatus status, List<ScheduledJob> schedule,
                         Map<String, Double> loads, double objective, double bestBound,
                         int variables, int constraints, long wallTimeMs, String solverVersion) {
        public Result {
            schedule = List.copyOf(schedule);
            loads = Collections.unmodifiableMap(new LinkedHashMap<>(loads));
        }
    }

    public static List<Job> sampleJobs() {
        return List.of(new Job("A", 20), new Job("B", 30), new Job("C", 50));
    }

    public Result solve(List<Job> jobs, List<String> machines) {
        jobs = List.copyOf(jobs);
        machines = List.copyOf(machines);
        if (jobs.isEmpty() || machines.isEmpty()) {
            throw new IllegalArgumentException("Jobs and machines must not be empty");
        }
        Set<String> ids = new HashSet<>();
        long horizon = 0;
        for (Job job : jobs) {
            if (!ids.add(job.id())) throw new IllegalArgumentException("Duplicate job: " + job.id());
            horizon = Math.addExact(horizon, job.duration());
        }
        Set<String> machineIds = new HashSet<>();
        for (String machine : machines) {
            if (machine.isBlank() || !machineIds.add(machine)) {
                throw new IllegalArgumentException("Invalid or duplicate machine: " + machine);
            }
        }

        Loader.loadNativeLibraries();
        MPSolver solver = MPSolver.createSolver("SCIP");
        if (solver == null) throw new IllegalStateException("SCIP is not available");
        try {
            solver.setTimeLimit(10_000);
            int n = jobs.size();
            int k = machines.size();

            // 1. 变量：X[i][m] = 1 表示工单 i 分配给设备 m，否则为 0。
            MPVariable[][] x = new MPVariable[n][k];
            for (int i = 0; i < n; i++) {
                for (int m = 0; m < k; m++) {
                    x[i][m] = solver.makeBoolVar("X_" + i + "_" + m);
                }
            }
            // L_m 是设备 m 的总负载；Cmax 是所有设备的最晚完工时刻。
            MPVariable[] load = new MPVariable[k];
            for (int m = 0; m < k; m++) {
                load[m] = solver.makeNumVar(0, horizon, "L_" + m);
            }
            MPVariable cmax = solver.makeNumVar(0, horizon, "Cmax");

            // 2. 约束一：每张工单恰好分配一台设备，Σ_m X[i][m] = 1。
            for (int i = 0; i < n; i++) {
                MPConstraint assignment = solver.makeConstraint(1, 1, "assign_" + i);
                for (int m = 0; m < k; m++) {
                    assignment.setCoefficient(x[i][m], 1);
                }
            }

            // 3. 约束二：L_m = Σ_i p_i * X[i][m]。
            // 移项：L_m - Σ_i p_i * X[i][m] = 0。
            for (int m = 0; m < k; m++) {
                MPConstraint capacity = solver.makeConstraint(0, 0, "load_" + m);
                capacity.setCoefficient(load[m], 1);
                for (int i = 0; i < n; i++) {
                    capacity.setCoefficient(x[i][m], -jobs.get(i).duration());
                }
            }

            // 4. 约束三：Cmax >= L_m。移项：Cmax - L_m >= 0。
            for (int m = 0; m < k; m++) {
                MPConstraint latest = solver.makeConstraint(0, Double.POSITIVE_INFINITY, "latest_" + m);
                latest.setCoefficient(cmax, 1);
                latest.setCoefficient(load[m], -1);
            }

            // 5. 目标：min Cmax。负载总和固定，不是本题的优化目标。
            MPObjective objective = solver.objective();
            objective.setCoefficient(cmax, 1);
            objective.setMinimization();

            MPSolver.ResultStatus status = solver.solve();
            if (status != MPSolver.ResultStatus.OPTIMAL && status != MPSolver.ResultStatus.FEASIBLE) {
                throw new IllegalStateException("No usable solution; SCIP status = " + status);
            }
            if (!solver.verifySolution(EPS, true)) {
                throw new IllegalStateException("Solver solution failed mathematical validation");
            }

            // 6. 读取设备指派：本题无其他时间约束，同机按输入顺序连续加工，
            // 因此无需给每张工单建 S/E 或 Big-M 排序变量。
            List<ScheduledJob> schedule = new ArrayList<>();
            Map<String, Double> loads = new LinkedHashMap<>();
            for (int m = 0; m < k; m++) {
                long time = 0;
                for (int i = 0; i < n; i++) {
                    if (x[i][m].solutionValue() > 0.5) {
                        Job job = jobs.get(i);
                        long end = Math.addExact(time, job.duration());
                        schedule.add(new ScheduledJob(job, machines.get(m), time, end));
                        time = end;
                    }
                }
                loads.put(machines.get(m), load[m].solutionValue());
            }
            Result result = new Result(status, schedule, loads, objective.value(),
                    objective.bestBound(), solver.numVariables(), solver.numConstraints(),
                    solver.wallTime(), solver.solverVersion());

            // 7. 独立按业务规则验算，不直接信任求解器输出。
            ScheduleValidator.validate(jobs, machines, result);
            return result;
        } finally {
            solver.delete();
        }
    }
}
