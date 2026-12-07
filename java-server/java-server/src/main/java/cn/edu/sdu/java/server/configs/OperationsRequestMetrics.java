package cn.edu.sdu.java.server.configs;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** 汇总本次启动后的接口请求，用于工作台查看服务进程状态 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class OperationsRequestMetrics extends OncePerRequestFilter {
    private final AtomicLong requests = new AtomicLong();
    private final AtomicLong failures = new AtomicLong();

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
        boolean completed = false;
        try {
            chain.doFilter(request, response);
            completed = true;
        } finally {
            requests.incrementAndGet();
            if (!completed || response.getStatus() >= 500) {
                failures.incrementAndGet();
            }
        }
    }

    /** 返回启动后已处理的请求、服务端错误数和运行秒数 */
    public Map<String, Long> snapshot() {
        long duration = ManagementFactory.getRuntimeMXBean().getUptime();
        return Map.of("requests", requests.get(), "failures", failures.get(), "seconds", duration / 1000);
    }
}
