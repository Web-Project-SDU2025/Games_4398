package cn.edu.sdu.java.server.controllers;

import cn.edu.sdu.java.server.payload.request.DataRequest;
import cn.edu.sdu.java.server.payload.response.DataResponse;
import cn.edu.sdu.java.server.services.PasswordRecoveryService;
import cn.edu.sdu.java.server.util.CommonMethod;
import cn.edu.sdu.java.server.util.AccountFields;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 提供管理员签发重置码与登录页重设密码的入口 */
@RestController
public class PasswordRecoveryController {
    private final PasswordRecoveryService recovery;

    /** 保存重置服务，两条入口共用校验与有效期规则 */
    public PasswordRecoveryController(PasswordRecoveryService recovery) {
        this.recovery = recovery;
    }

    /** 管理员核验用户身份后，按账号编号申请重置码 */
    @PostMapping("/api/admin/account/recoveryCode")
    @PreAuthorize("hasRole('ADMIN')")
    public DataResponse issue(@RequestBody DataRequest request) {
        Integer userId = AccountFields.integer(request, "userId");
        if (userId == null || userId < 1) {
            return CommonMethod.getReturnMessageError("请选择要重置密码的账户");
        }
        return recovery.issue(userId);
    }

    /** 接收未登录用户的重置表单，交由服务校验全部凭据 */
    @PostMapping("/auth/resetPassword")
    public DataResponse reset(@RequestBody DataRequest request) {
        return recovery.reset(request);
    }
}
