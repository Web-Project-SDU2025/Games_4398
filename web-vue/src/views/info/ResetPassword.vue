<template>
  <main class="auth-page auth-recovery">
    <section class="auth-panel">
      <h1>重置密码</h1>
      <p>联系管理员核验身份，获取一次性重置码。</p>
      <form v-if="!completed" class="auth-recovery-form" @submit.prevent="submitReset">
        <fieldset :disabled="submitting">
          <label class="auth-field">账号<input v-model.trim="username" autocomplete="username" :maxlength="limits.USERNAME_LIMIT" required /></label>
          <label class="auth-field">一次性重置码<input v-model.trim="recoveryCode" autocomplete="one-time-code" :minlength="limits.RECOVERY_CODE_LENGTH" :maxlength="limits.RECOVERY_CODE_LENGTH" required /></label>
          <label class="auth-field">新密码<input v-model="password" type="password" autocomplete="new-password" :maxlength="limits.REGISTER_PASSWORD_LIMIT" required /></label>
          <label class="auth-field">确认密码<input v-model="confirmPassword" type="password" autocomplete="new-password" :maxlength="limits.REGISTER_PASSWORD_LIMIT" required /></label>
          <div class="auth-field">
            <label for="reset-captcha">图形验证码</label>
            <div class="captcha-row">
              <input id="reset-captcha" v-model.trim="validateCode" inputmode="numeric" autocomplete="off" pattern="[0-9]{4}" :maxlength="limits.CAPTCHA_LENGTH" required />
              <button class="captcha-button" type="button" :disabled="captchaLoading" aria-label="刷新图形验证码" @click="refresh">
                <img v-if="captchaImage" :src="captchaImage" alt="图形验证码" width="108" height="40" />
                <span v-else>刷新</span>
              </button>
            </div>
          </div>
          <button class="auth-submit" type="submit" :disabled="captchaLoading || !captchaImage">设置新密码</button>
        </fieldset>
      </form>
      <p role="status">{{ notice || captchaError }}</p>
      <RouterLink class="auth-recovery-link" to="/Login">返回登录</RouterLink>
    </section>
  </main>
</template>

<script>
import { createLoginForm, refreshCaptcha } from "../../logic/auth.js";
import * as limits from "../../logic/limits.js";
import { resetPassword } from "../../services/userServ.js";
import { passwordProblem } from "../../logic/account.js";

export default {
  // 重用登录页的验证码状态，重置码和成功状态仅在当前页面保存
  data: function recoveryState() {
    const form = createLoginForm();
    form.limits = limits;
    form.recoveryCode = "";
    form.completed = false;
    return form;
  },
  // 打开重置页面后读取一张图形验证码
  created: function initialiseRecovery() {
    this.refresh();
  },
  methods: {
    // 刷新图片时清理之前输入的验证码
    refresh: function refresh() {
      return refreshCaptcha(this);
    },
    // 由服务器验证一次性重置码，成功后清除表单里的密码和重置码
    submitReset: async function submitReset() {
      if (this.submitting || !this.captchaImage) {
        return;
      }
      this.notice = passwordProblem(this.password, limits.REGISTER_PASSWORD_LIMIT);
      if (this.notice) {
        return;
      }
      if (this.password !== this.confirmPassword) {
        this.notice = "两次输入的新密码不一致";
        return;
      }
      this.submitting = true;
      this.notice = "";
      try {
        const values = {
          username: this.username,
          recoveryCode: this.recoveryCode,
          password: this.password,
          validateCodeId: this.validateCodeId,
          validateCode: this.validateCode,
        };
        const result = await resetPassword(values);
        if (result.code !== 0) {
          this.notice = result.msg || "密码重置失败";
          await this.refresh();
          return;
        }
        this.password = "";
        this.confirmPassword = "";
        this.recoveryCode = "";
        this.completed = true;
        this.notice = "密码已更新，请返回登录";
      } catch (error) {
        this.notice = "请求未完成，请刷新验证码后重试";
        await this.refresh();
      } finally {
        this.submitting = false;
      }
    },
  },
};
</script>
