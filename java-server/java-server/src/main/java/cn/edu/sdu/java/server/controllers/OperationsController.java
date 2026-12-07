package cn.edu.sdu.java.server.controllers;

import cn.edu.sdu.java.server.configs.OperationsRequestMetrics;
import cn.edu.sdu.java.server.payload.request.DataRequest;
import cn.edu.sdu.java.server.payload.response.DataResponse;
import cn.edu.sdu.java.server.services.OperationsService;
import cn.edu.sdu.java.server.util.CommonMethod;
import java.time.format.DateTimeParseException;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 提供管理员运营工作台的数据入口 */
@RestController
@PreAuthorize("hasRole('ADMIN')")
public class OperationsController {
    private final OperationsService operations;
    private final OperationsRequestMetrics metrics;

    /** 保存数据库统计服务与接口请求计数器 */
    public OperationsController(OperationsService operations, OperationsRequestMetrics metrics) {
        this.operations = operations;
        this.metrics = metrics;
    }

    /** 返回选择日期内的运营数据与进程启动后的监控数据 */
    @PostMapping("/api/admin/operations/report")
    public DataResponse report(@RequestBody DataRequest request) {
        try {
            Map<String, Object> result = operations.report(request);
            result.put("monitor", metrics.snapshot());
            return CommonMethod.getReturnData(result);
        } catch (DateTimeParseException error) {
            return CommonMethod.getReturnMessageError("日期格式不正确");
        } catch (IllegalArgumentException error) {
            return CommonMethod.getReturnMessageError(error.getMessage());
        }
    }
}
