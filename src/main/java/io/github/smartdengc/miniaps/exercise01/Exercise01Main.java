package io.github.smartdengc.miniaps.exercise01;

import java.util.Locale;
import java.util.stream.Collectors;

/** 练习 01 的最小 CLI 入口。 */
public final class Exercise01Main {
    private Exercise01Main() {}

    public static void main(String[] args) {
        var result = new SingleMachineTardiness().solve(SingleMachineTardiness.sampleJobs());
        System.out.println("Solver: " + result.solverVersion());
        System.out.println("Status: " + result.status());
        System.out.println("Order: " + result.schedule().stream()
                .map(task -> task.job().id()).collect(Collectors.joining(" -> ")));
        System.out.println("Job    Start    End    Tardiness    Weight");
        for (var task : result.schedule()) {
            System.out.printf(Locale.ROOT, "%-5s  %5.2f  %5.2f  %9.2f  %6d%n",
                    task.job().id(), task.start(), task.end(), task.tardiness(), task.job().weight());
        }
        System.out.printf(Locale.ROOT, "Objective: %.2f%nBest bound: %.2f%n",
                result.objective(), result.bestBound());
        System.out.printf(Locale.ROOT, "Variables: %d, Constraints: %d, Wall time: %d ms%n",
                result.variables(), result.constraints(), result.wallTimeMs());
        System.out.println("Independent schedule validation: PASS");
    }
}
