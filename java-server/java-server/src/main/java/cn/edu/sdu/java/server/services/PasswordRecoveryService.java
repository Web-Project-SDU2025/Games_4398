package cn.edu.sdu.java.server.services;

import cn.edu.sdu.java.server.models.User;
import cn.edu.sdu.java.server.payload.request.DataRequest;
import cn.edu.sdu.java.server.payload.response.DataResponse;
import cn.edu.sdu.java.server.repositorys.UserRepository;
import cn.edu.sdu.java.server.util.CommonMethod;
import cn.edu.sdu.java.server.util.FieldLimits;
import cn.edu.sdu.java.server.util.LoginControlUtil;
import cn.edu.sdu.java.server.util.AccountFields;
import java.util.regex.Pattern;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 管理员发放一次性重置码，持码用户通过登录页重设密码 */
@Service
public class PasswordRecoveryService {
    /** 重置码留给用户的使用时间 */
    private static final Duration CODE_LIFETIME = Duration.ofMinutes(15);
    /** 本机最多同时保留的有效重置码数量 */
    private static final int CODE_LIMIT = 200;
    /** 重置码由 UUID 生成，表单保存带连字符的完整编号 */
    private static final Pattern CODE_FORMAT = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}");
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final Map<Integer, RecoveryCode> codes = new HashMap<>();

    /** 保存账户仓库和项目统一使用的密码编码器 */
    public PasswordRecoveryService(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    /** 为指定的游戏用户签发一次性重置码，同一账户的旧码同时作废 */
    public DataResponse issue(Integer userId) {
        Optional<User> found = users.findById(userId);
        if (found.isEmpty()) {
            return CommonMethod.getReturnMessageError("账户不存在");
        }
        User user = found.get();
        if (!"ROLE_GAME_USER".equals(user.getUserType().getName())) {
            return CommonMethod.getReturnMessageError("管理员账户请联系系统维护人员处理");
        }

        String code = UUID.randomUUID().toString();
        String encodedCode = encoder.encode(code);
        Instant now = Instant.now();
        Instant expires = now.plus(CODE_LIFETIME);
        synchronized (codes) {
            // 清掉过期数据，重置码只保存哈希，签发时仅显示一次明文
            Iterator<RecoveryCode> pendingCodes = codes.values().iterator();
            while (pendingCodes.hasNext()) {
                RecoveryCode pending = pendingCodes.next();
                if (expired(pending)) {
                    pendingCodes.remove();
                }
            }
            if (codes.size() >= CODE_LIMIT && !codes.containsKey(userId)) {
                return CommonMethod.getReturnMessageError("待使用的重置码过多，请稍后再试");
            }
            codes.put(userId, new RecoveryCode(encodedCode, user.getPassword(), expires));
        }
        Map<String, Object> result = new HashMap<>();
        result.put("code", code);
        result.put("minutes", CODE_LIFETIME.toMinutes());
        return CommonMethod.getReturnData(result);
    }

    /** 校验验证码和重置码，成功后通过原密码哈希保护并发更新 */
    @Transactional
    public DataResponse reset(DataRequest request) {
        String username = request.getString("username");
        String code = request.getString("recoveryCode");
        String password = request.getString("password");
        if (!(request.get("username") instanceof String) || !(request.get("password") instanceof String)
                || !validFields(username, code, password)) {
            return CommonMethod.getReturnMessageError("请检查账号、重置码和新密码的填写格式");
        }
        boolean captchaValid = LoginControlUtil.getInstance().checkAndRemoveCode(
                AccountFields.integer(request, "validateCodeId"), request.getString("validateCode"));
        if (!captchaValid) {
            return CommonMethod.getReturnMessageError("图形验证码错误或已失效");
        }

        Optional<User> found = users.findByUserName(username);
        if (found.isEmpty()) {
            return invalidCode();
        }
        User user = found.get();
        if (!"ROLE_GAME_USER".equals(user.getUserType().getName())) {
            return invalidCode();
        }
        synchronized (codes) {
            RecoveryCode entry = codes.get(user.getUserId());
            if (entry == null || expired(entry) || !entry.passwordHash.equals(user.getPassword())) {
                return invalidCode();
            }
            if (!encoder.matches(code, entry.codeHash)) {
                return invalidCode();
            }
            String nextHash = encoder.encode(password);
            int changed = users.replacePassword(user.getUserId(), entry.passwordHash, nextHash);
            if (changed != 1) {
                return invalidCode();
            }
            // 删除已用码，同时数据库中的旧哈希失效，重复提交也无法更新密码
            codes.remove(user.getUserId());
        }
        return CommonMethod.getReturnMessageOK();
    }

    /** 判断用户名、重置码和新密码是否在允许的输入范围内 */
    private boolean validFields(String username, String code, String password) {
        if (username == null || username.isBlank() || username.length() > FieldLimits.USERNAME) {
            return false;
        }
        if (code == null || !CODE_FORMAT.matcher(code).matches()) {
            return false;
        }
        return AccountFields.validPassword(password, FieldLimits.PASSWORD);
    }

    /** 判断记录是否已到期，签发清理和用户校验共用相同规则 */
    private static boolean expired(RecoveryCode code) {
        return !code.expires.isAfter(Instant.now());
    }

    /** 返回统一失败提示，避免向访客透露账号是否存在 */
    private DataResponse invalidCode() {
        return CommonMethod.getReturnMessageError("账号或重置码不正确，或重置码已失效");
    }

    /** 保存重置码哈希、签发时的密码哈希和到期时间 */
    private static class RecoveryCode {
        private final String codeHash;
        private final String passwordHash;
        private final Instant expires;

        /** 记录重置码、当时的密码和到期时间，以便校验是否仍有效 */
        private RecoveryCode(String codeHash, String passwordHash, Instant expires) {
            this.codeHash = codeHash;
            this.passwordHash = passwordHash;
            this.expires = expires;
        }
    }
}
