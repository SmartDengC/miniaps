package io.github.smartdengc.miniaps.exercise01;

import com.google.ortools.Loader;
import com.google.ortools.linearsolver.MPConstraint;
import com.google.ortools.linearsolver.MPObjective;
import com.google.ortools.linearsolver.MPSolver;
import com.google.ortools.linearsolver.MPVariable;

import java.util.List;

/**
 * 单设备多工单排产
 *
 * @author 邓聪
 * @since 2026/12/29 23:42
 */
public class SingleMachineTardinessCopy {

    public record Job(String id, int duration, int due, int weight) {
        public Job {
            if (id == null || duration < 0 || due < 0 || weight < 0) {
                throw new IllegalArgumentException("非法参数");
            }
        }
    }

    public static List<Job> sampleJobs() {
        return List.of(
                new Job("A", 30, 60, 1),
                new Job("B", 40, 40, 2),
                new Job("C", 50, 90, 1)
        );
    }

    public String solve(List<Job> jobs) {
        long horizon = 0;
        for (Job job : jobs) {
            horizon += job.duration();
        }
        Loader.loadNativeLibraries();
        MPSolver solver = MPSolver.createSolver("SCIP");
        double inf = Double.POSITIVE_INFINITY;
        // 变量 S， E， T
        double m = horizon;
        int n = jobs.size();
        MPVariable[] start = new MPVariable[n];
        MPVariable[] end = new MPVariable[n];
        MPVariable[] tardiness = new MPVariable[n];

        // 变量的取值就定义出来了
        for (int i = 0; i < n; i++) {
            String id = jobs.get(i).id();
            start[i] = solver.makeNumVar(0, horizon, "S_" + id);
            end[i] = solver.makeNumVar(0, horizon, "E_" + id);
            tardiness[i] = solver.makeNumVar(0, horizon, "T_" + id);
        }

        // 约束
        // 1、每个工单做够规定的时间，E_i - S_i = duration
        // 2、同一个设备同一时刻只能做一个工单，
        // 3、只有超过交期才算延期时间，不然延期时间就等于 0

        for (int i = 0; i < n; i++) {
            MPConstraint duration = solver.makeConstraint(jobs.get(i).duration, jobs.get(i).duration, "duration_" + jobs.get(i).id);
            duration.setCoefficient(end[i], 1);
            duration.setCoefficient(start[i], -1);
        }

        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                String pair = jobs.get(i).id + "_" + jobs.get(j).id;
                MPVariable y = solver.makeBoolVar("Y_" + pair);

                MPConstraint iBeforeJ = solver.makeConstraint(-m, inf, "before_" + pair);
                iBeforeJ.setCoefficient(start[j], 1);
                iBeforeJ.setCoefficient(end[i], -1);
                iBeforeJ.setCoefficient(y, -m);

                MPConstraint jBeforeI = solver.makeConstraint(0, inf, "after_" + pair);
                jBeforeI.setCoefficient(start[i], 1);
                jBeforeI.setCoefficient(end[j], -1);
                jBeforeI.setCoefficient(y, m);
            }
        }

        for (int i = 0; i < n; i++) {
            MPConstraint late = solver.makeConstraint(-jobs.get(i).due, inf, "tardiness_" + jobs.get(i).id);
            late.setCoefficient(tardiness[i], 1);
            late.setCoefficient(end[i], -1);
        }

        // 目标函数
        MPObjective objective = solver.objective();
        for (int i = 0; i < n; i++) {
            objective.setCoefficient(tardiness[i], jobs.get(i).weight);
        }
        objective.setMinimization();

        MPSolver.ResultStatus status = solver.solve();
        if (status != MPSolver.ResultStatus.OPTIMAL && status != MPSolver.ResultStatus.FEASIBLE) {
            throw new IllegalStateException("非法状态");
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(jobs.get(i).id);
            sb.append(":");
            sb.append(start[i].solutionValue());
        }
        return sb.toString();
    }

    public static void main(String[] args) {
        SingleMachineTardinessCopy solver = new SingleMachineTardinessCopy();
        System.out.printf(solver.solve(sampleJobs()));
    }

}

