<template>
  <AccountGridPanel class="game-page" title="个人资料" icon="i-ep-postcard">
    <form
      class="account-grid-form motion-results"
      @submit.prevent="save"
      :aria-busy="loaded && loading"
    >
      <div class="profile-avatar-editor">
        <span class="profile-avatar-preview" aria-hidden="true">
          <img v-if="preview" :src="preview" alt="" />
          <template v-else>{{ avatarLetter }}</template>
        </span>
        <div>
          <label>更换头像
            <input type="file" accept="image/jpeg,image/png,image/webp" :disabled="loading || !loaded" @change="chooseAvatar" />
          </label>
          <small>JPG、PNG 或 WebP，最多 8 MB。保存后生效。</small>
          <button v-if="preview" type="button" :disabled="loading" @click="restoreAvatar">恢复默认头像</button>
        </div>
      </div>
      <label>账号<input :value="form.username" readonly /></label>
      <label
        >昵称<input v-model="form.name" :maxlength="limits.NAME_LIMIT" required
      /></label>
      <label
        >邮箱<input
          v-model="form.email"
          type="email"
          :maxlength="limits.EMAIL_LIMIT"
      /></label>
      <label
        >电话<input v-model="form.phone" :maxlength="limits.PHONE_LIMIT"
      /></label>
      <label
        >个人签名<textarea
          v-model="form.signature"
          :maxlength="limits.SIGNATURE_LIMIT"
        ></textarea>
      </label>
      <div class="account-grid-actions">
        <button type="submit" :disabled="loading || preparing || !loaded"><span>保存</span></button>
      </div>
      <span v-toast="notice"></span>
    </form>
  </AccountGridPanel>
</template>
<script>
import { getProfile, saveProfile } from "../../services/gameUserServ";
import * as limits from "../../logic/limits.js";
import { useAppStore } from "../../stores/app.js";
import AccountGridPanel from "../../components/AccountGridPanel.vue";
import { prepareAvatar } from "../../tools/profileAvatar.js";
import { profileProblem } from "../../logic/account.js";
export default {
  components: { AccountGridPanel: AccountGridPanel },
  // 创建独立资料表单，加载结果只填入当前页面
  data: function data() {
    return {
      form: {},
      notice: "",
      loading: false,
      loaded: false,
      limits: limits,
      avatarChange: null,
      selection: 0,
      preparing: false,
    };
  },
  computed: {
    // 未选新图片时显示服务器返回的头像，空字符串表示恢复默认
    preview: function preview() {
      if (this.avatarChange !== null) {
        return this.avatarChange;
      }
      return this.form.avatar || "";
    },
    // 未上传头像时使用昵称或账号的首字
    avatarLetter: function avatarLetter() {
      const name = this.form.name || this.form.username || "人";
      return Array.from(name)[0];
    },
  },
  // 打开资料页或弹窗时，读取当前登录账户的个人资料
  created: async function created() {
    const token = useAppStore().userInfo.token;
    this.loading = true;
    try {
      const result = await getProfile();
      if (token !== useAppStore().userInfo.token) {
        return;
      }
      if (result.code === 0 && result.data && typeof result.data.username === "string") {
        this.form = result.data;
        this.loaded = true;
      } else {
        this.notice = result.msg || "个人资料为空，请重新打开";
      }
    } catch (error) {
      if (token === useAppStore().userInfo.token) {
        this.notice = "加载失败";
      }
    } finally {
      this.loading = false;
    }
  },
  methods: {
    // 只预览最后一次选择的图片，读取失败时保留当前头像
    chooseAvatar: async function chooseAvatar(event) {
      const input = event.target;
      const file = input.files[0];
      if (!file) {
        return;
      }
      input.value = "";
      this.selection = this.selection + 1;
      const selection = this.selection;
      this.preparing = true;
      this.notice = "";
      try {
        const avatar = await prepareAvatar(file);
        if (selection === this.selection) {
          this.avatarChange = avatar;
        }
      } catch (error) {
        if (selection === this.selection) {
          this.notice = error.message || "头像读取失败";
        }
      } finally {
        if (selection === this.selection) {
          this.preparing = false;
        }
      }
    },
    // 清除预览并作废尚未完成的读取，点击保存后才清空数据库头像
    restoreAvatar: function restoreAvatar() {
      this.selection = this.selection + 1;
      this.preparing = false;
      this.avatarChange = "";
    },
    // 提交当前表单，保存成功后把这份资料同步到概览和顶栏
    save: async function save() {
      if (this.loading || this.preparing || !this.loaded) {
        return;
      }
      this.notice = profileProblem(this.form, false);
      if (this.notice) {
        return;
      }
      this.loading = true;
      const store = useAppStore();
      const token = store.userInfo.token;
      const profile = Object.assign({}, this.form);
      const values = Object.assign({}, profile);
      delete values.avatar;
      if (this.avatarChange !== null) {
        values.avatarChange = this.avatarChange;
      }
      try {
        const result = await saveProfile(values);
        if (token !== store.userInfo.token) {
          return;
        }
        if (result.code === 0) {
          if (this.avatarChange !== null) {
            if (!result.data || typeof result.data.avatar !== "string") {
              this.notice = "当前后端未确认头像保存，请重启更新后的后端再试";
              return;
            }
            profile.avatar = result.data.avatar;
          }
          // 保存接口返回操作结果，已提交字段同步到当前资料，登录信息继续保留
          store.profile = profile;
          this.form.avatar = profile.avatar;
          this.avatarChange = null;
          store.userInfo.perName = profile.name;
          this.notice = "保存成功";
        } else {
          this.notice = result.msg;
        }
      } catch (error) {
        if (token === store.userInfo.token) {
          this.notice = "保存失败";
        }
      } finally {
        this.loading = false;
      }
    },
  },
};
</script>
