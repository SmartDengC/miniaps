package io.github.smartdengc.miniaps.exercise01;

import com.google.ortools.Loader;
import com.google.ortools.linearsolver.MPConstraint;
import com.google.ortools.linearsolver.MPObjective;
import com.google.ortools.linearsolver.MPSolver;
import com.google.ortools.linearsolver.MPVariable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 练习 01：单机加权总延期最小化。
 * MILP 后端为 SCIP；不使用 CP-SAT。
 * 建模顺序与 docs/exercises/01-single-machine-weighted-tardiness.md 一致。
 */
public final class SingleMachineTardiness {
    private static final double EPS = 1e-6;

    // 输入参数：加工时间 p、交期 d、延期权重 w。
    public record Job(String id, int duration, int due, int weight) {
        public Job {
            if (id == null || id.isBlank() || duration <= 0 || due < 0 || weight <= 0) {
                throw new IllegalArgumentException("Invalid job: " + id);
            }
        }
    }

    public record ScheduledJob(Job job, double start, double end, double tardiness) {}

    public record Result(MPSolver.ResultStatus status, List<ScheduledJob> schedule,
                         double objective, double bestBound, int variables, int constraints,
                         long wallTimeMs, String solverVersion) {
        public Result {
            schedule = List.copyOf(schedule);
        }
    }

    public static List<Job> sampleJobs() {
        return List.of(new Job("A", 30, 60, 1),
                       new Job("B", 40, 40, 2),
                       new Job("C", 50, 90, 1));
    }

    public Result solve(List<Job> jobs) {
        jobs = List.copyOf(jobs);
        if (jobs.isEmpty()) {
            throw new IllegalArgumentException("At least one job is required");
        }
        Set<String> ids = new HashSet<>();
        long horizon = 0;
        for (Job job : jobs) {
            if (!ids.add(job.id())) {
                throw new IllegalArgumentException("Duplicate job: " + job.id());
            }
            horizon = Math.addExact(horizon, job.duration());
        }

        Loader.loadNativeLibraries();
        MPSolver solver = MPSolver.createSolver("SCIP");
        if (solver == null) {
            throw new IllegalStateException("SCIP is not available; check OR-Tools native libraries.");
        }
        try {
            solver.setTimeLimit(10_000);
            int n = jobs.size();
            double inf = Double.POSITIVE_INFINITY;
            // 文档 3.2：S、E、T ∈ [0,H]；Y ∈ {0,1}。
            // 所有工单均可从时刻 0 开始且非抢占，无需在最优方案中插入空闲。
            // H = Σp，故本题中 M=H 足以放宽不生效的先后约束。
            double m = horizon;
            MPVariable[] start = new MPVariable[n];
            MPVariable[] end = new MPVariable[n];
            MPVariable[] tardiness = new MPVariable[n];
            for (int i = 0; i < n; i++) {
                String id = jobs.get(i).id();
                start[i] = solver.makeNumVar(0, horizon, "S_" + id);
                end[i] = solver.makeNumVar(0, horizon, "E_" + id);
                tardiness[i] = solver.makeNumVar(0, horizon, "T_" + id);
            }

            // 文档 3.3：E_i - S_i = p_i。
            for (int i = 0; i < n; i++) {
                MPConstraint duration = solver.makeConstraint(jobs.get(i).duration(),
                        jobs.get(i).duration(), "duration_" + jobs.get(i).id());
                duration.setCoefficient(end[i], 1);
                duration.setCoefficient(start[i], -1);
            }

            // 文档 3.4：每对工单只定义一个 Y_ij（二元变量）。
            for (int i = 0; i < n; i++) {
                for (int j = i + 1; j < n; j++) {
                    String pair = jobs.get(i).id() + "_" + jobs.get(j).id();
                    MPVariable y = solver.makeBoolVar("Y_" + pair);

                    // S_j >= E_i - M(1-Y_ij)
                    // 移项：S_j - E_i - M*Y_ij >= -M
                    MPConstraint iBeforeJ = solver.makeConstraint(-m, inf, "before_" + pair);
                    iBeforeJ.setCoefficient(start[j], 1);
                    iBeforeJ.setCoefficient(end[i], -1);
                    iBeforeJ.setCoefficient(y, -m);

                    // S_i >= E_j - M*Y_ij
                    // 移项：S_i - E_j + M*Y_ij >= 0
                    MPConstraint jBeforeI = solver.makeConstraint(0, inf, "after_" + pair);
                    jBeforeI.setCoefficient(start[i], 1);
                    jBeforeI.setCoefficient(end[j], -1);
                    jBeforeI.setCoefficient(y, m);
                }
            }

            // 文档 3.5：T_i >= E_i - d_i，且 T_i 的下界已设为 0。
            for (int i = 0; i < n; i++) {
                MPConstraint late = solver.makeConstraint(-jobs.get(i).due(), inf,
                        "tardiness_" + jobs.get(i).id());
                late.setCoefficient(tardiness[i], 1);
                late.setCoefficient(end[i], -1);
            }

            // 文档 3.6：min Σw_i*T_i。A/B/C 的权重为 1/2/1。
            MPObjective objective = solver.objective();
            for (int i = 0; i < n; i++) {
                objective.setCoefficient(tardiness[i], jobs.get(i).weight());
            }
            objective.setMinimization();

            MPSolver.ResultStatus status = solver.solve();
            if (status != MPSolver.ResultStatus.OPTIMAL
                    && status != MPSolver.ResultStatus.FEASIBLE) {
                throw new IllegalStateException("No usable solution; SCIP status = " + status);
            }
            if (!solver.verifySolution(EPS, true)) {
                throw new IllegalStateException("Solver solution failed mathematical validation");
            }

            List<ScheduledJob> schedule = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                schedule.add(new ScheduledJob(jobs.get(i), start[i].solutionValue(),
                        end[i].solutionValue(), tardiness[i].solutionValue()));
            }
            schedule.sort(Comparator.comparingDouble(ScheduledJob::start));
            Result result = new Result(status, schedule, objective.value(), objective.bestBound(),
                    solver.numVariables(), solver.numConstraints(), solver.wallTime(),
                    solver.solverVersion());
            ScheduleValidator.validate(jobs, result);
            return result;
        } finally {
            solver.delete();
        }
    }
}
