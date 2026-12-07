<template>
  <div class="platform-account">
    <button
      class="workspace-account-profile workspace-wide-only"
      type="button" aria-haspopup="dialog" aria-label="打开个人资料"
      @click="$emit('profile')"
      :title="displayName + '的个人资料'"
    >
      <span class="workspace-avatar" aria-hidden="true">
        <img v-if="avatar" :src="avatar" alt="" />
        <template v-else>{{ avatarLetter }}</template>
      </span>
      <MarqueeText class="workspace-account-name" :text="displayName" />
    </button>
    <label class="workspace-user-menu" :class="{ 'is-switchable': enabled || switching }">
      <MarqueeText class="workspace-account-caption" :text="displayName" :title="displayName" />
      <span class="account-select-wrap">
        <select
          aria-label="切换账号"
          :title="selectedLabel"
          :value="userInfo.username"
          :disabled="!enabled || switching"
          @change="switchUser"
        >
          <option v-if="accounts.length === 0" :value="userInfo.username">
            {{ selectedLabel }}
          </option>
          <option v-for="item in accounts" :key="item.username" :value="item.username">
            {{ optionLabel(item) }}
          </option>
        </select>
        <MarqueeText :key="selectedLabel" class="account-select-label" :text="selectedLabel" aria-hidden="true" />
      </span>
    </label>
    <button
      class="workspace-logout"
      type="button"
      aria-label="退出登录"
      title="退出登录"
      @click="$emit('logout')"
    >
      <span class="i-ep-switch-button" aria-hidden="true"></span>
    </button>
  </div>
</template>

<script>
import { useAppStore } from "../stores/app.js";
import { getSwitchAccounts } from "../services/userServ.js";
import { landingPage } from "../logic/navigation.js";
import {
  getDisplayName,
  getRoleName,
  getErrorMessage,
} from "../logic/account.js";

export default {
  props: { userInfo: Object },
  emits: ["logout", "notice", "profile"],
  // 账号选择的等待状态与选项只属于这个控件，不放进整个工作区
  data: function switcherState() {
    return { accounts: [], enabled: false, switching: false };
  },
  computed: {
    // 从当前登录账户的资料读取头像，账户切换时随仓库一起更新
    avatar: function avatar() {
      const profile = useAppStore().profile;
      if (profile && profile.userId === this.userInfo.id) {
        return profile.avatar;
      }
      return "";
    },
    // 昵称过长时由样式省略，完整内容保留在提示中
    displayName: function displayName() {
      return getDisplayName(this.userInfo);
    },
    // 使用昵称首字作为个人资料入口标记
    avatarLetter: function avatarLetter() {
      return Array.from(this.displayName)[0] || "人";
    },
    // 同时给选择框提供完整文字，极窄屏下仍可查看当前身份
    selectedLabel: function selectedLabel() {
      return this.optionLabel(this.userInfo);
    },
  },
  // 第一次显示控件时读取一次选项，普通页面切换不重复请求
  created: function loadInitialAccounts() {
    this.loadAccounts();
  },
  watch: {
    "userInfo.username": "loadAccounts",
  },
  methods: {
    // 根据目标账户生成单行标签，完整标签同时供提示读取
    optionLabel: function optionLabel(item) {
      return item.username + " · " + getRoleName(item.role);
    },
    // 按当前令牌读取切号选项，失败时清空选项并保留当前登录
    loadAccounts: async function loadAccounts() {
      const token = this.userInfo.token;
      this.enabled = false;
      this.accounts = [];
      try {
        const result = await getSwitchAccounts(token);
        if (token !== this.userInfo.token) {
          return;
        }
        if (!result || !Array.isArray(result.accounts)) {
          throw new Error("账户选项格式不正确");
        }
        this.enabled = result.enabled === true;
        this.accounts = result.accounts;
      } catch (error) {
        if (token === this.userInfo.token) {
          this.$emit("notice", "检查账号列表读取失败，当前账号仍可正常使用");
        }
      }
    },
    // 后端凭证和菜单都成功后再切换身份，失败时保留原账号并恢复选择框
    switchUser: async function switchUser(event) {
      const username = event.target.value;
      event.target.value = this.userInfo.username;
      if (
        !this.enabled ||
        this.switching ||
        username === this.userInfo.username
      ) {
        return;
      }
      this.switching = true;
      this.$emit("notice", "正在切换账号");
      try {
        const store = useAppStore();
        await store.switchAccount(username);
        await this.$router.replace(landingPage(store.userInfo.role));
        this.$emit("notice", "");
      } catch (error) {
        this.$emit("notice", getErrorMessage(error, "切号失败，请重新登录"));
      } finally {
        this.switching = false;
      }
    },
  },
};
</script>
