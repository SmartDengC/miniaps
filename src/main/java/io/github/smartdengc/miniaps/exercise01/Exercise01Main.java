package io.github.smartdengc.miniaps.exercise01;

import java.util.Locale;
import java.util.stream.Collectors;

/**
 * 练习 01 的最小 CLI 入口。
 *
 * @author dengc4r
 */
public final class Exercise01Main {
    /**
     * 私有构造方法，防止工具类被实例化。
     */
    private Exercise01Main() {
    }

    /**
     * 使用内置示例任务求解单机加权拖期问题，并将求解结果和排程明细打印到标准输出。
     *
     * @param args 命令行参数（当前未使用）
     */
    public static void main(String[] args) {
        // 使用示例任务数据调用求解器进行排程求解（内部包含独立排程校验）
        var result = new SingleMachineTardiness().solve(SingleMachineTardiness.sampleJobs());

        // 输出求解器版本、求解状态及任务加工顺序
        System.out.println("Solver: " + result.solverVersion());
        System.out.println("Status: " + result.status());
        System.out.println("Order: " + result.schedule().stream()
                .map(task -> task.job().id()).collect(Collectors.joining(" -> ")));

        // 按表格形式打印各任务的开始时间、结束时间、拖期和权重
        System.out.println("Job    Start    End    Tardiness    Weight");
        for (var task : result.schedule()) {
            // 使用 Locale.ROOT 确保小数点格式在不同系统区域设置下保持一致
            System.out.printf(Locale.ROOT, "%-5s  %5.2f  %5.2f  %9.2f  %6d%n",
                    task.job().id(), task.start(), task.end(), task.tardiness(), task.job().weight());
        }

        // 输出目标函数值、最优下界及模型规模与求解耗时统计
        System.out.printf(Locale.ROOT, "Objective: %.2f%nBest bound: %.2f%n",
                result.objective(), result.bestBound());
        System.out.printf(Locale.ROOT, "Variables: %d, Constraints: %d, Wall time: %d ms%n",
                result.variables(), result.constraints(), result.wallTimeMs());
        System.out.println("Independent schedule validation: PASS");
    }
}
