package cn.edu.sdu.java.server;

import cn.edu.sdu.java.server.payload.request.DataRequest;
import cn.edu.sdu.java.server.util.AccountFields;
import cn.edu.sdu.java.server.util.FieldLimits;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** 验证账户表单的空值、类型和长度边界 */
class AccountFieldsTests {
    /** 确认新账户字符规则，同时覆盖中文密码的字节边界 */
    @Test
    void checksCredentials() {
        assertTrue(AccountFields.validUsername("访客_01.demo"));
        assertFalse(AccountFields.validUsername(" "));
        assertFalse(AccountFields.validUsername("account/name"));
        assertFalse(AccountFields.validUsername(123));
        assertFalse(AccountFields.validUsername("a".repeat(FieldLimits.USERNAME + 1)));
        assertFalse(AccountFields.validPassword("  ", FieldLimits.PASSWORD));
        assertTrue(AccountFields.validPassword("字".repeat(24), FieldLimits.PASSWORD));
        assertFalse(AccountFields.validPassword("字".repeat(25), FieldLimits.PASSWORD));
    }

    /** 邮箱和电话可留空，填写时需要满足对应的格式和长度 */
    @Test
    void checksProfileFields() {
        DataRequest request = new DataRequest();
        assertFalse(AccountFields.profileError(request, "name").isEmpty());
        request.add("name", "小橙");
        assertEquals("", AccountFields.profileError(request, "name"));
        request.add("email", "player+game@example.com");
        request.add("phone", "+86 138-1234-5678");
        assertEquals("", AccountFields.profileError(request, "name"));
        for (String email : List.of("a@", "a..b@example.com", "a@example..com", "x".repeat(61))) {
            request.add("email", email);
            assertFalse(AccountFields.profileError(request, "name").isEmpty());
        }
        request.add("email", "");
        for (String phone : List.of("1", "1381234567x", "1234567890123456")) {
            request.add("phone", phone);
            assertFalse(AccountFields.profileError(request, "name").isEmpty());
        }
        request.add("phone", null);
        request.add("signature", List.of("文字"));
        assertFalse(AccountFields.profileError(request, "name").isEmpty());
        request.add("signature", "字".repeat(FieldLimits.SIGNATURE + 1));
        assertFalse(AccountFields.profileError(request, "name").isEmpty());
    }

    /** 编号支持整数字符串，避免小数和越界编号被转换为其他账户 */
    @Test
    void checksIntegerFields() {
        DataRequest request = new DataRequest();
        assertNull(AccountFields.integer(request, "userId"));
        request.add("userId", "12");
        assertEquals(12, AccountFields.integer(request, "userId"));
        for (String value : List.of("NaN", "1.8", "2147483648", "abc")) {
            request.add("userId", value);
            assertNull(AccountFields.integer(request, "userId"));
        }
    }
}
