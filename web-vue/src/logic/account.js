import * as limits from "./limits.js";
export { REGISTER_PASSWORD_LIMIT, CHANGE_PASSWORD_LIMIT } from "./limits.js";

// 概览展示的基础资料和顺序，登录时间沿用后端北京时间文字
const PROFILE_FIELDS = [
  { name: "email", label: "邮箱" },
  { name: "phone", label: "电话" },
  { name: "createTime", label: "注册时间" },
  { name: "lastLoginTime", label: "最近登录" },
];

// 新账号支持字母、数字和常用分隔符，登录旧账号时沿用原名
const USERNAME_FORMAT = /^[\p{L}0-9_.-]+$/u;
// 邮箱域名至少有两个部分，支持带加号和点的常用邮箱
const EMAIL_FORMAT = /^[a-z0-9_%+'-]+(?:[.][a-z0-9_%+'-]+)*@[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:[.][a-z0-9](?:[a-z0-9-]*[a-z0-9])?)+$/i;
// 区号前允许加号，数字组可用空格或短横线分隔
const PHONE_FORMAT = /^[+]?[0-9]+(?:[ -][0-9]+)*$/;
// BCrypt 接受的 UTF-8 密码字节上限
const PASSWORD_BYTE_LIMIT = 72;

// 检查新密码是否在数据库和 BCrypt 编码器允许的范围内
export function passwordProblem(value, limit) {
  if (typeof value !== "string" || !value.trim()) {
    return "密码不能为空或全是空格";
  }
  if (value.length > limit) {
    return "密码最多 " + limit + " 个字符";
  }
  const encoder = new TextEncoder();
  const bytes = encoder.encode(value);
  if (bytes.length > PASSWORD_BYTE_LIMIT) {
    return "密码编码后超过 72 字节，请缩短密码";
  }
  return "";
}

// 新建账户时同时检查账号和初始密码，编辑资料时只检查可修改的字段
export function profileProblem(form, creating) {
  if (!form || typeof form !== "object") {
    return "缺少账户资料";
  }
  if (creating) {
    if (typeof form.username !== "string" || form.username.length > limits.USERNAME_LIMIT || !USERNAME_FORMAT.test(form.username)) {
      return "账号最多 20 个字符，可使用字母、数字、下划线、点和短横线";
    }
    const problem = passwordProblem(form.password, limits.REGISTER_PASSWORD_LIMIT);
    if (problem) {
      return problem;
    }
  }
  if (typeof form.name !== "string" || !form.name.trim() || form.name.length > limits.NAME_LIMIT) {
    return "请填写昵称，最多 " + limits.NAME_LIMIT + " 个字符";
  }
  if (form.email != null && form.email !== "" && (typeof form.email !== "string" || form.email.length > limits.EMAIL_LIMIT || !EMAIL_FORMAT.test(form.email))) {
    return "邮箱格式不正确或过长";
  }
  if (form.phone != null && form.phone !== "") {
    if (typeof form.phone !== "string" || form.phone.length > limits.PHONE_LIMIT || !PHONE_FORMAT.test(form.phone)) {
      return "电话号码格式不正确";
    }
    const digits = form.phone.replace(/[^0-9]/g, "");
    if (digits.length < 7 || digits.length > 15) {
      return "电话号码需要 7 至 15 位数字";
    }
  }
  if (form.signature != null && (typeof form.signature !== "string" || form.signature.length > limits.SIGNATURE_LIMIT)) {
    return "签名格式不正确或过长";
  }
  return "";
}

// 返回固定顺序的个人资料字段，空值使用统一符号，原资料保留独立
export function profileDetails(profile) {
  const details = [];
  for (const field of PROFILE_FIELDS) {
    let value = "—";
    if (profile && profile[field.name]) {
      value = String(profile[field.name]);
    }
    details.push({ label: field.label, value: value });
  }
  return details;
}

/** 根据账户资料返回昵称；没有昵称时使用账号 */
export function getDisplayName(user) {
  if (user.perName) {
    return user.perName;
  }
  return user.username;
}

/** 将后端角色名称转成界面上的中文名称 */
export function getRoleName(role) {
  if (role === "ROLE_ADMIN") {
    return "管理员";
  }
  return "游戏用户";
}

/** 检查旧密码、新密码和确认密码，返回错误文字；通过时返回空字符串 */
export function checkPasswordChange(
  oldPassword,
  newPassword,
  confirmation,
) {
  if (!oldPassword || !newPassword) {
    return "旧密码和新密码不能为空";
  }
  if (oldPassword === newPassword) {
    return "新密码和旧密码相同，不能修改";
  }
  if (newPassword !== confirmation) {
    return "两次输入的新密码不一致";
  }
  return passwordProblem(newPassword, limits.CHANGE_PASSWORD_LIMIT);
}

/** 按注册协议整理字段，界面状态由表单自身管理 */
export function createRegistration(form) {
  return {
    username: form.username,
    name: form.name,
    email: form.email,
    password: form.password,
    validateCodeId: form.validateCodeId,
    validateCode: form.validateCode,
  };
}

/** 优先显示服务器错误；网络异常时使用调用方提供的提示 */
export function getErrorMessage(error, fallback) {
  if (error.response) {
    const response = error.response.data;
    if (response && response.msg) {
      return response.msg;
    }
  } else if (error.message && !error.isAxiosError) {
    return error.message;
  }
  return fallback;
}
