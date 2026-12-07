package cn.edu.sdu.java.server;

import cn.edu.sdu.java.server.configs.OperationsRequestMetrics;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.junit.jupiter.api.Assertions.*;

/** 验证监控仅采集业务接口，平均值与峰值使用相同的请求范围 */
class OperationsRequestMetricsTests {
    /** 模拟指定路径的一次请求，按指定状态结束 */
    private void complete(OperationsRequestMetrics metrics, String path, int status) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setServletPath(path);
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setStatus(status);
        metrics.doFilter(request, response, new MockFilterChain());
    }

    /** 先验证冷启动状态，再比较两次请求的累计平均耗时 */
    @Test
    void reportsTimingOnlyForCompletedApiRequests() throws Exception {
        OperationsRequestMetrics metrics = new OperationsRequestMetrics();
        complete(metrics, "/favicon.svg", 200);
        assertFalse(metrics.snapshot().containsKey("averageMillis"));
        complete(metrics, "/api/one", 200);
        double first = metrics.snapshot().get("averageMillis").doubleValue();
        complete(metrics, "/auth/two", 503);
        Map<String, Number> result = metrics.snapshot();
        assertEquals(2L, result.get("requests"));
        assertEquals(1L, result.get("failures"));
        double mean = result.get("averageMillis").doubleValue();
        double peak = result.get("longestMillis").doubleValue();
        assertTrue(mean >= 0 && mean <= peak);
        assertEquals(Math.max(first, 2 * mean - first), peak, 0.000001);
    }
}
