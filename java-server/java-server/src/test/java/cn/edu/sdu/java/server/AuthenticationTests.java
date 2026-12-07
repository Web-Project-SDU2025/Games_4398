package cn.edu.sdu.java.server;

import cn.edu.sdu.java.server.payload.request.DataRequest;
import cn.edu.sdu.java.server.payload.request.LoginRequest;
import cn.edu.sdu.java.server.models.User;
import cn.edu.sdu.java.server.repositorys.UserRepository;
import cn.edu.sdu.java.server.util.LoginControlUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import java.util.Map;
import java.util.Base64;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

/** 使用开发库验证认证接口，测试写入由事务回滚 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthenticationTests {
    @Autowired
    private MockMvc client;
    @Autowired
    private ObjectMapper mapper;
    @Autowired
    private UserRepository users;

    /** 生成带有效验证码的管理员请求，每次调用使用新验证码 */
    private LoginRequest loginRequest() {
        LoginRequest request = new LoginRequest();
        request.setUsername("admin");
        request.setPassword("123456");
        Map<String, Object> captcha = LoginControlUtil.getInstance().getValidateCodeDataMap();
        Integer captchaId = (Integer) captcha.get("validateCodeId");
        request.setValidateCodeId(captchaId);
        request.setValidateCode(LoginControlUtil.getInstance().getValidateCode(captchaId));
        return request;
    }

    /** 将请求转换为 JSON 并提交，后续断言保留原 HTTP 状态 */
    private ResultActions send(String path, Object request) throws Exception {
        String body = mapper.writeValueAsString(request);
        return client.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    /** 校验验证码图片的 PNG 字节与解码结果，空图片会使断言失败 */
    @Test
    void captchaImageIsValidPng() throws Exception {
        MvcResult result = send("/auth/getValidateCode", new DataRequest()).andReturn();
        String response = result.getResponse().getContentAsString();
        String image = mapper.readTree(response).path("data").path("img").asText();
        assertTrue(image.startsWith("data:image/png;base64,"));
        String base64 = image.substring(image.indexOf(',') + 1);
        byte[] bytes = Base64.getDecoder().decode(base64);
        assertEquals(0x89, bytes[0] & 0xff);
        assertNotNull(ImageIO.read(new ByteArrayInputStream(bytes)));
    }

    /** 检查缺失、错误和重复验证码对应的登录拒绝结果 */
    @Test
    void loginRequiresCaptchaAndRejectsReuse() throws Exception {
        LoginRequest missing = new LoginRequest();
        missing.setUsername("admin");
        missing.setPassword("123456");
        send("/auth/login", missing).andExpect(status().isBadRequest());
        LoginRequest wrong = loginRequest();
        wrong.setValidateCode("wrong");
        send("/auth/login", wrong).andExpect(status().isBadRequest());
        LoginRequest valid = loginRequest();
        send("/auth/login", valid).andExpect(status().isOk()).andExpect(jsonPath("$.token").isString());
        send("/auth/login", valid).andExpect(status().isBadRequest());
    }

    /** 密码错误时返回未授权状态和统一提示 */
    @Test
    void badPasswordReturnsReadableMessage() throws Exception {
        LoginRequest request = loginRequest();
        request.setPassword("incorrect-password");
        send("/auth/login", request).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.msg").value("账号或密码不正确"));
    }

    /** 验证注册、登录和重复账号分支，写入在测试事务结束后回滚 */
    @Test
    void registrationRequiresCaptchaAndPreventsDuplicates() throws Exception {
        DataRequest request = new DataRequest();
        request.add("username", "auth_check");
        request.add("password", "Test123!");
        request.add("name", "注册验证");
        send("/auth/registerUser", request).andExpect(jsonPath("$.code").value(1));
        LoginRequest captcha = loginRequest();
        request.add("validateCodeId", captcha.getValidateCodeId());
        request.add("validateCode", captcha.getValidateCode());
        send("/auth/registerUser", request).andExpect(jsonPath("$.code").value(0));
        LoginRequest registeredLogin = loginRequest();
        registeredLogin.setUsername("auth_check");
        registeredLogin.setPassword("Test123!");
        MvcResult loginResult = send("/auth/login", registeredLogin).andReturn();
        assertEquals(200, loginResult.getResponse().getStatus());
        String loginBody = loginResult.getResponse().getContentAsString();
        String token = mapper.readTree(loginBody).path("token").asText();
        assertFalse(token.isBlank());
        client.perform(post("/api/base/getMenuList")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"data\":{}}"))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").isNotEmpty());
        LoginRequest duplicateCaptcha = loginRequest();
        request.add("validateCodeId", duplicateCaptcha.getValidateCodeId());
        request.add("validateCode", duplicateCaptcha.getValidateCode());
        send("/auth/registerUser", request).andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.msg").value("账号已经存在"));
    }

    /** 验证普通用户无权签发，管理员发码后只能凭有效验证码重置一次 */
    @Test
    void recoveryRequiresAdminAndValidCodes() throws Exception {
        LoginRequest captcha = loginRequest();
        String username = "reset_check";
        DataRequest registration = new DataRequest();
        registration.add("username", username);
        registration.add("name", "重置检查");
        registration.add("password", "OldPass123!");
        registration.add("validateCodeId", captcha.getValidateCodeId());
        registration.add("validateCode", captcha.getValidateCode());
        send("/auth/registerUser", registration).andExpect(jsonPath("$.code").value(0));
        User account = users.findByUserName(username).orElseThrow();
        DataRequest issue = new DataRequest();
        issue.add("userId", account.getUserId());
        String issueBody = mapper.writeValueAsString(issue);
        String issuePath = "/api/admin/account/recoveryCode";
        client.perform(post(issuePath).with(user(username).roles("GAME_USER"))
                .contentType(MediaType.APPLICATION_JSON).content(issueBody))
                .andExpect(status().isForbidden());
        MvcResult issued = client.perform(post(issuePath).with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(issueBody))
                .andExpect(jsonPath("$.code").value(0)).andReturn();
        String issueResult = issued.getResponse().getContentAsString();
        String code = mapper.readTree(issueResult).path("data").path("code").asText();
        assertEquals(36, code.length());

        // 同一个重置码允许纠正输入错误，使用成功后即使换图形验证码也不能重放
        DataRequest reset = new DataRequest();
        reset.add("username", username);
        reset.add("recoveryCode", code);
        reset.add("password", "NewPass123!");
        String resetPath = "/auth/resetPassword";
        send(resetPath, reset).andExpect(jsonPath("$.code").value(1));
        captcha = loginRequest();
        reset.add("validateCodeId", captcha.getValidateCodeId());
        reset.add("validateCode", captcha.getValidateCode());
        send(resetPath, reset).andExpect(jsonPath("$.code").value(0));
        captcha = loginRequest();
        reset.add("validateCodeId", captcha.getValidateCodeId());
        reset.add("validateCode", captcha.getValidateCode());
        send(resetPath, reset).andExpect(jsonPath("$.code").value(1));
        LoginRequest nextLogin = loginRequest();
        nextLogin.setUsername(username);
        nextLogin.setPassword("NewPass123!");
        send("/auth/login", nextLogin).andExpect(status().isOk());
    }

    /** 使用实际数据库查询工作台，普通玩家没有访问运营统计的权限 */
    @Test
    void operationsReportRequiresAdmin() throws Exception {
        String location = "/api/admin/operations/report";
        String body = mapper.writeValueAsString(new DataRequest());
        client.perform(post(location).with(user("player").roles("GAME_USER"))
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        client.perform(post(location).with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.ledger.orders").isNumber())
                .andExpect(jsonPath("$.data.daily.length()").value(7))
                .andExpect(jsonPath("$.data.monitor.requests").isNumber())
                .andExpect(jsonPath("$.data.monitor.heapUsedBytes").isNumber())
                .andExpect(jsonPath("$.data.monitor.liveThreads").isNumber())
                .andExpect(jsonPath("$.data.monitor.peakThreads").isNumber());
    }
}
