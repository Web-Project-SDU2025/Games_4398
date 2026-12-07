package cn.edu.sdu.java.server.configs;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.lang.management.ThreadMXBean;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** 汇总本次启动后的接口请求，用于工作台查看服务进程状态 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class OperationsRequestMetrics extends OncePerRequestFilter {
    private long requests;
    private long failures;
    private double totalMillis;
    private double longestMillis;

    /** 只统计业务和认证接口，网页、脚本和游戏素材不进入计数 */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return !path.startsWith("/api/") && !path.startsWith("/auth/");
    }

    /** 在请求结束时记录响应状态，未处理的异常也记为服务端失败 */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        long start = System.nanoTime();
        boolean completed = false;
        try {
            chain.doFilter(request, response);
            completed = true;
        } finally {
            long elapsed = System.nanoTime() - start;
            record(elapsed, !completed || response.getStatus() >= 500);
        }
    }

    /** 在同一次更新中记录完成请求的数量、耗时和失败状态 */
    private synchronized void record(long elapsedNanos, boolean failed) {
        double millis = elapsedNanos / 1_000_000.0;
        requests = requests + 1;
        totalMillis = totalMillis + millis;
        longestMillis = Math.max(longestMillis, millis);
        if (failed) {
            failures = failures + 1;
        }
    }

    /** 返回同一批已完成请求的统计，第一次请求完成前不计算平均值 */
    private synchronized Map<String, Number> requestSnapshot() {
        Map<String, Number> values = new LinkedHashMap<>();
        values.put("requests", requests);
        values.put("failures", failures);
        values.put("longestMillis", longestMillis);
        if (requests > 0) {
            values.put("averageMillis", totalMillis / requests);
        }
        return values;
    }

    /** 读取 JVM 堆和平台线程的当前值，未知的堆上限不参与百分比计算 */
    public Map<String, Number> snapshot() {
        Map<String, Number> values = requestSnapshot();
        long uptime = ManagementFactory.getRuntimeMXBean().getUptime();
        values.put("seconds", uptime / 1000);
        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        values.put("heapUsedBytes", heap.getUsed());
        if (heap.getMax() > 0) {
            values.put("heapMaxBytes", heap.getMax());
            values.put("heapPercent", 100.0 * heap.getUsed() / heap.getMax());
        }
        ThreadMXBean threads = ManagementFactory.getThreadMXBean();
        int live = threads.getThreadCount();
        values.put("liveThreads", live);
        values.put("peakThreads", threads.getPeakThreadCount());
        return values;
    }
}
