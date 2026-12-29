package io.github.smartdengc.miniaps.exercise01;

import com.google.ortools.Loader;
import com.google.ortools.linearsolver.MPConstraint;
import com.google.ortools.linearsolver.MPObjective;
import com.google.ortools.linearsolver.MPSolver;
import com.google.ortools.linearsolver.MPVariable;

import java.util.*;

/**
 * 练习 01：单机加权总延期最小化。
 * MILP 后端为 SCIP；不使用 CP-SAT。
 * 建模顺序与 docs/exercises/01-single-machine-weighted-tardiness.md 一致。
 *
 * @author dengc4r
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

    public record ScheduledJob(Job job, double start, double end, double tardiness) {
    }

    /**
     * 求解结果记录，包含求解器状态、调度方案、目标值、最优界、模型规模及耗时等信息。
     * 其中 schedule 在构造时会被复制为不可变列表，保证不可变性。
     */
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

    /**
     * 对给定的工单列表求解单机加权总延期最小化问题（基于 SCIP 的 MILP 建模）。
     *
     * <p>建模步骤与 {@code docs/exercises/01-single-machine-weighted-tardiness.md} 一致：
     * <ol>
     *   <li>定义各工单的开始时间 S、结束时间 E、拖期 T 以及工单对的先后二元变量 Y；</li>
     *   <li>添加工时约束 E_i - S_i = p_i；</li>
     *   <li>添加 Big-M 先后约束，确保同一时刻仅加工一个工单；</li>
     *   <li>添加拖期约束 T_i &gt;= E_i - d_i；</li>
     *   <li>最小化加权总延期 Σw_i * T_i。</li>
     * </ol>
     *
     * @param jobs 待排程的工单列表（不能为空且工单 ID 不能重复）
     * @return 求解结果，包含求解状态、按开始时间排序的排程明细、目标值及求解器统计信息
     * @throws IllegalArgumentException 输入列表为空或存在重复工单 ID
     * @throws IllegalStateException    SCIP 不可用、无可用解或数值/业务校验失败
     * @throws ArithmeticException      总加工时长超出 {@code long} 范围
     */
    public Result solve(List<Job> jobs) {
        // 防御性复制并校验输入：不能为空、不能有重复 ID，同时累计总加工时长作为 horizon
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

        // 加载 OR-Tools 原生库并初始化 SCIP 求解器
        Loader.loadNativeLibraries();
        MPSolver solver = MPSolver.createSolver("SCIP");
        if (solver == null) {
            throw new IllegalStateException("SCIP is not available; check OR-Tools native libraries.");
        }
        try {
            // 设置求解时限为 10 秒（单位：毫秒）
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
                // 添加工单加工时长约束：E_i - S_i = p_i，确保结束时刻与开始时刻之差等于实际加工时长。
                MPConstraint duration = solver.makeConstraint(jobs.get(i).duration(),
                        jobs.get(i).duration(), "duration_" + jobs.get(i).id());
                // 将结束时刻变量 E_i 的系数设为 1，用于构建加工时长约束 E_i - S_i = p_i。
                duration.setCoefficient(end[i], 1);
                // 将开始时刻变量 S_i 的系数设为 -1，完成加工时长约束 E_i - S_i = p_i 的构建。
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

            // 求解 MILP 模型
            MPSolver.ResultStatus status = solver.solve();
            // 检查求解状态，仅接受最优或可行解
            if (status != MPSolver.ResultStatus.OPTIMAL
                    && status != MPSolver.ResultStatus.FEASIBLE) {
                throw new IllegalStateException("No usable solution; SCIP status = " + status);
            }
            // 对求解结果进行数值精度校验
            if (!solver.verifySolution(EPS, true)) {
                throw new IllegalStateException("Solver solution failed mathematical validation");
            }

            // 从求解器中提取各变量值，按开始时间排序后封装为结果
            List<ScheduledJob> schedule = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                schedule.add(new ScheduledJob(jobs.get(i), start[i].solutionValue(),
                        end[i].solutionValue(), tardiness[i].solutionValue()));
            }
            schedule.sort(Comparator.comparingDouble(ScheduledJob::start));
            Result result = new Result(status, schedule, objective.value(), objective.bestBound(),
                    solver.numVariables(), solver.numConstraints(), solver.wallTime(),
                    solver.solverVersion());
            // 对排程结果做独立的业务约束校验
            ScheduleValidator.validate(jobs, result);
            return result;
        } finally {
            // 释放底层 C++ 求解器资源
            solver.delete();
        }
    }
}
