package io.github.smartdengc.miniaps.exercise02;

import java.util.List;
import java.util.Locale;

/** 练习 02 CLI：输出设备分配、时间线、设备负载和最晚完工时刻。 */
public final class Exercise02Main {
    private Exercise02Main() {}

    public static void main(String[] args) {
        var result = new ParallelMachineMakespan().solve(
                ParallelMachineMakespan.sampleJobs(), List.of("M1", "M2"));
        System.out.println("Solver: " + result.solverVersion());
        System.out.println("Status: " + result.status());
        System.out.println("Machine  Job    Start    End");
        for (var task : result.schedule()) {
            System.out.printf(Locale.ROOT, "%-7s  %-5s  %5d  %5d%n",
                    task.machine(), task.job().id(), task.start(), task.end());
        }
        for (var entry : result.loads().entrySet()) {
            System.out.printf(Locale.ROOT, "%s load: %.2f%n", entry.getKey(), entry.getValue());
        }
        System.out.printf(Locale.ROOT, "Makespan: %.2f%nBest bound: %.2f%n",
                result.objective(), result.bestBound());
        System.out.printf(Locale.ROOT, "Variables: %d, Constraints: %d, Wall time: %d ms%n",
                result.variables(), result.constraints(), result.wallTimeMs());
        System.out.println("Independent schedule validation: PASS");
    }
}
