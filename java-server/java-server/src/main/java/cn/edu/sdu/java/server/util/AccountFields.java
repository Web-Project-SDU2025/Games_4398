package cn.edu.sdu.java.server.util;

import cn.edu.sdu.java.server.payload.request.DataRequest;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** 注册、资料编辑和找回密码共用的账户字段校验 */
public final class AccountFields {
    // 新账号接受中英文字母、数字、下划线、点和短横线
    private static final Pattern USERNAME = Pattern.compile("[\\p{L}0-9_.-]+");
    // 邮箱域名的每一段都以字母或数字开头和结尾
    private static final String DOMAIN_PART = "[a-zA-Z0-9](?:[a-zA-Z0-9-]*[a-zA-Z0-9])?";
    private static final Pattern EMAIL = Pattern.compile("[a-zA-Z0-9_%+'-]+(?:[.][a-zA-Z0-9_%+'-]+)*@"
            + DOMAIN_PART + "(?:[.]" + DOMAIN_PART + ")+");
    // 电话可带国际区号，用空格或短横线分隔数字组
    private static final Pattern PHONE = Pattern.compile("[+]?[0-9]+(?:[ -][0-9]+)*");
    private static final int MIN_PHONE_DIGITS = 7;
    private static final int MAX_PHONE_DIGITS = 15;
    // BCrypt 最多处理七十二字节，中文密码按 UTF-8 字节数校验
    private static final int PASSWORD_BYTES = 72;

    /** 校验规则没有实例状态 */
    private AccountFields() {
    }

    /** 从请求中读取整数或十进制整数字符串，拒绝小数、溢出和非数字 */
    public static Integer integer(DataRequest request, String key) {
        Object value = request.get(key);
        if (value instanceof Integer) {
            return (Integer) value;
        }
        if (!(value instanceof String)) {
            return null;
        }
        try {
            return Integer.valueOf((String) value);
        } catch (NumberFormatException error) {
            return null;
        }
    }

    /** 检查新账号名称的长度与字符，旧账号仍可用原名称登录 */
    public static boolean validUsername(Object value) {
        if (!(value instanceof String)) {
            return false;
        }
        String name = (String) value;
        return name.length() <= FieldLimits.USERNAME && USERNAME.matcher(name).matches();
    }

    /** 按表单字符上限与编码器字节上限检查新密码 */
    public static boolean validPassword(Object value, int limit) {
        if (!(value instanceof String)) {
            return false;
        }
        String password = (String) value;
        if (password.isBlank() || password.length() > limit) {
            return false;
        }
        return password.getBytes(StandardCharsets.UTF_8).length <= PASSWORD_BYTES;
    }

    /** 可选字段允许空值，数组和对象不能作为文本写入 */
    private static boolean validText(Object value, int limit) {
        if (value == null) {
            return true;
        }
        if (!(value instanceof String)) {
            return false;
        }
        String text = (String) value;
        return text.length() <= limit;
    }

    /** 检查个人资料，返回第一条字段错误，空字符串表示可以保存 */
    public static String profileError(DataRequest request, String nameKey) {
        return profileError(request, nameKey, true);
    }

    /** 编辑已有账户时允许省略昵称，显式提交的昵称仍需完整校验 */
    public static String profileError(DataRequest request, String nameKey, boolean requireName) {
        Object name = request.get(nameKey);
        boolean checkName = requireName || (request.getData() != null && request.getData().containsKey(nameKey));
        if (checkName && (!(name instanceof String) || ((String) name).isBlank() || !validText(name, FieldLimits.NAME))) {
            return "请填写有效昵称，最多 " + FieldLimits.NAME + " 个字符";
        }
        Object email = request.get("email");
        if (!validText(email, FieldLimits.EMAIL)) {
            return "邮箱格式不正确或过长";
        }
        if (email != null && !email.equals("") && !EMAIL.matcher((String) email).matches()) {
            return "邮箱格式不正确";
        }
        Object phone = request.get("phone");
        if (!validText(phone, FieldLimits.CONTACT)) {
            return "电话号码格式不正确或过长";
        }
        if (phone != null && !phone.equals("")) {
            String number = (String) phone;
            String digits = number.replaceAll("[^0-9]", "");
            if (!PHONE.matcher(number).matches() || digits.length() < MIN_PHONE_DIGITS || digits.length() > MAX_PHONE_DIGITS) {
                return "电话应包含 7 至 15 位数字，可带国际区号、空格或短横线";
            }
        }
        if (!validText(request.get("signature"), FieldLimits.SIGNATURE)) {
            return "签名格式不正确或超过 " + FieldLimits.SIGNATURE + " 个字符";
        }
        return "";
    }
}
