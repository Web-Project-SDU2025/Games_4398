<template>
  <section class="game-page account-management">
    <h2>账户管理</h2>
    <form class="game-toolbar" @submit.prevent="query">
      <label>账号或昵称<input v-model="search" :maxlength="searchLimit" /></label
      ><button type="submit">查询</button>
      <button type="button" @click="edit(null)">添加账户</button>
    </form>
    <span v-toast="notice"></span>
    <div class="game-table-wrap motion-results" :aria-busy="loaded && loading">
      <table class="game-table">
        <thead>
          <tr>
            <th>编号</th>
            <th>账号</th>
            <th>昵称</th>
            <th>角色</th>
            <th>字块币</th>
            <th>游戏</th>
            <th>收藏</th>
            <th>记录</th>
            <th>登录次数</th>
            <th>最近登录</th>
            <th>创建时间</th>
            <th>邮箱</th>
            <th>电话</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="account in accounts" :key="account.userId">
            <td>{{ account.userId }}</td>
            <td>{{ account.username }}</td>
            <td>{{ account.name }}</td>
            <td>{{ roleName(account.role) }}</td>
            <td>{{ formatCoins(account.balance) }}</td>
            <td>{{ account.gameCount }}</td>
            <td>{{ account.favoriteCount }}</td>
            <td>{{ account.recordCount }}</td>
            <td>{{ account.loginCount || 0 }}</td>
            <td>{{ account.lastLoginTime || "—" }}</td>
            <td>{{ account.createTime || "—" }}</td>
            <td>{{ account.email }}</td>
            <td>{{ account.phone }}</td>
            <td class="game-actions">
              <button type="button" @click="openGameLibrary(account)">
                查看游戏库
              </button>
              <button type="button" @click="openAdjustment(account)">
                调整字块币
              </button>
              <RouterLink
                :to="{
                  path: '/BlockcoinManage',
                  query: { userId: account.userId },
                }"
                >收支记录</RouterLink
              >
              <button @click="edit(account)">编辑</button>
              <button v-if="account.role === 'ROLE_GAME_USER'" type="button" @click="openRecovery(account)">
                密码重置码
              </button>
              <button
                v-if="
                  account.username !== 'admin' &&
                  account.userId !== currentUserId
                "
                @click="remove(account)"
              >
                删除
              </button>
            </td>
          </tr>
          <tr v-if="accounts.length === 0">
            <td colspan="14">暂无账户</td>
          </tr>
        </tbody>
      </table>
    </div>
    <dialog ref="editor">
      <form class="game-form" @submit.prevent="save">
        <h3>账户资料</h3>
        <label
          >账号<input
            v-model="form.username"
            :readonly="editing"
            :maxlength="limits.USERNAME_LIMIT"
            required
        /></label>
        <label v-if="!editing"
          >初始密码<input
            v-model="form.password"
            type="password"
            :maxlength="limits.REGISTER_PASSWORD_LIMIT"
            required
        /></label>
        <label
          >昵称<input
            v-model="form.name"
            :maxlength="limits.NAME_LIMIT"
            required
        /></label>
        <label
          >角色<select
            v-model="form.role"
            :disabled="
              form.username === 'admin' || form.userId === currentUserId
            "
          >
            <option value="ROLE_GAME_USER">游戏用户</option>
            <option value="ROLE_ADMIN">管理员</option>
          </select></label
        >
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
        <div class="game-actions">
          <button type="submit" :disabled="saving">保存</button
          ><button type="button" :disabled="saving" @click="close">取消</button>
        </div>
        <span v-toast="editorNotice"></span>
      </form>
    </dialog>
    <dialog ref="recovery" @close="clearRecovery">
      <div class="game-form">
        <h3>为 {{ recoveryAccount }} 签发重置码</h3>
        <p>核验本人身份后，将重置码单独交给该用户。再次签发会使旧码失效。</p>
        <label v-if="recoveryCode">重置码（{{ recoveryMinutes }} 分钟内有效）
          <input :value="recoveryCode" readonly />
        </label>
        <p v-if="recoveryNotice" role="status">{{ recoveryNotice }}</p>
        <div class="game-actions">
          <button v-if="!recoveryCode" type="button" :disabled="recoveryPending" @click="issueRecovery">确认身份并签发</button>
          <button type="button" :disabled="recoveryPending" @click="closeRecovery">关闭</button>
        </div>
      </div>
    </dialog>
    <BlockcoinAdjustment ref="adjustment" @changed="assetsChanged" />
    <AccountGameLibrary ref="library" @changed="assetsChanged" />
  </section>
</template>
<script>
import {
  getAccounts,
  createAccount,
  saveAccount,
  deleteAccount,
} from "../../services/gameUserServ";
import { createAccountForm } from "../../logic/forms.js";
import { getRoleName, profileProblem } from "../../logic/account.js";
import { messageConform } from "../../tools/messageBox.js";
import { useAppStore } from "../../stores/app.js";
import * as limits from "../../logic/limits.js";
import { ADMIN_SEARCH_LIMIT } from "../../logic/admin.js";
import { coinAmount } from "../../logic/store.js";
import BlockcoinAdjustment from "../../components/BlockcoinAdjustment.vue";
import AccountGameLibrary from "../../components/AccountGameLibrary.vue";
import { useWalletStore } from "../../stores/wallet.js";
import { generalRequest } from "../../services/genServ.js";

// 签发重置码需由服务器核验管理员身份
const RECOVERY_PATH = "/api/admin/account/recoveryCode";

export default {
  name: "AccountManage",
  components: {
    BlockcoinAdjustment: BlockcoinAdjustment,
    AccountGameLibrary: AccountGameLibrary,
  },
  // 创建当前页面的独立表单，重新进入页面时从空状态开始
  data: function data() {
    return {
      limits: limits,
      searchLimit: ADMIN_SEARCH_LIMIT,
      search: "",
      accounts: [],
      form: {},
      editing: false,
      notice: "",
      editorNotice: "",
      loading: false,
      loaded: false,
      saving: false,
      recoveryUserId: null,
      recoveryAccount: "",
      recoveryCode: "",
      recoveryMinutes: 0,
      recoveryNotice: "",
      recoveryPending: false,
    };
  },
  // 进入账户管理页时，先加载未筛选的账户列表
  created: function created() {
    this.query();
  },
  computed: {
    // 返回当前账户编号，删除按钮据此保留当前登录账户
    currentUserId: function currentUserId() {
      return useAppStore().userInfo.id;
    },
  },
  methods: {
    // 在签发前显示目标账户，留出核验身份的步骤
    openRecovery: function openRecovery(account) {
      this.clearRecovery();
      this.recoveryUserId = account.userId;
      this.recoveryAccount = account.username;
      this.$refs.recovery.showModal();
    },
    // 获取一次性重置码，切换账户或关闭弹窗后丢弃迟到的结果
    issueRecovery: async function issueRecovery() {
      if (this.recoveryPending || !this.recoveryUserId) {
        return;
      }
      this.recoveryPending = true;
      this.recoveryNotice = "";
      const userId = this.recoveryUserId;
      const token = useAppStore().userInfo.token;
      try {
        const result = await generalRequest(RECOVERY_PATH, { userId: userId });
        const dialog = this.$refs.recovery;
        if (!dialog || !dialog.open || this.recoveryUserId !== userId || useAppStore().userInfo.token !== token) {
          return;
        }
        if (result.code !== 0) {
          this.recoveryNotice = result.msg || "签发失败";
          return;
        }
        if (!result.data || typeof result.data.code !== "string" || result.data.code.length !== limits.RECOVERY_CODE_LENGTH
            || !Number.isSafeInteger(result.data.minutes) || result.data.minutes < 1) {
          this.recoveryNotice = "重置码信息不完整，请重新签发";
          return;
        }
        this.recoveryCode = result.data.code;
        this.recoveryMinutes = result.data.minutes;
      } catch (error) {
        this.recoveryNotice = "签发失败，请重试";
      } finally {
        this.recoveryPending = false;
      }
    },
    // 关闭弹窗，明文重置码随弹窗清除
    closeRecovery: function closeRecovery() {
      this.$refs.recovery.close();
    },
    // 擦除弹窗保存的账号、重置码和提示
    clearRecovery: function clearRecovery() {
      this.recoveryUserId = null;
      this.recoveryAccount = "";
      this.recoveryCode = "";
      this.recoveryMinutes = 0;
      this.recoveryNotice = "";
    },
    // 查看目标账户的持有游戏，弹窗负责读取与撤回确认
    openGameLibrary: function openGameLibrary(account) {
      this.$refs.library.open(account);
    },
    // 余额调整弹窗与原资料编辑表单分别维护
    openAdjustment: function openAdjustment(account) {
      this.$refs.adjustment.open(account);
    },
    // 操作完成后更新账户表，修改当前账户时同步商城和个人列表缓存
    assetsChanged: async function assetsChanged(userId) {
      await this.query();
      const store = useAppStore();
      if (store.userInfo.id === userId) {
        store.dataChanged("games");
        store.dataChanged("records");
        await useWalletStore().refresh();
      }
    },
    // 把账户角色转成中文名称
    roleName: function roleName(role) {
      return getRoleName(role);
    },
    // 按搜索词查询账户，切号后不显示旧账户发起的查询结果
    query: async function query() {
      if (this.loading) {
        return;
      }
      this.loading = true;
      this.notice = "";
      const token = useAppStore().userInfo.token;
      try {
        const result = await getAccounts(this.search);
        if (token !== useAppStore().userInfo.token) {
          return;
        }
        if (result.code === 0 && Array.isArray(result.data)) {
          this.accounts = result.data;
          this.loaded = true;
        } else {
          this.notice = result.msg || "账户列表格式不正确";
        }
      } catch (error) {
        if (token === useAppStore().userInfo.token) {
          this.notice = "加载失败";
        }
      } finally {
        this.loading = false;
      }
    },
    // 编辑账户，使用独立表单保存输入
    edit: function edit(account) {
      this.editing = false;
      this.editorNotice = "";
      this.form = createAccountForm(account);
      if (account) {
        this.editing = true;
      }
      this.$refs.editor.showModal();
    },
    // 根据编辑状态新增或更新账户，保存失败时保留管理员填写的内容
    save: async function save() {
      if (this.saving) {
        return;
      }
      this.editorNotice = profileProblem(this.form, !this.editing);
      if (this.editorNotice) {
        return;
      }
      this.saving = true;
      try {
        let result;
        if (this.editing) {
          result = await saveAccount(this.form);
        } else {
          result = await createAccount(this.form);
        }
        if (result.code !== 0) {
          this.editorNotice = result.msg;
          return;
        }
        this.close();
        await this.query();
      } catch (error) {
        this.editorNotice = "保存失败";
      } finally {
        this.saving = false;
      }
    },
    // 关闭账户编辑框，取消时不提交草稿
    close: function close() {
      this.$refs.editor.close();
    },
    // 管理员确认账号后才删除它，成功后重新读取账户列表
    remove: async function remove(account) {
      const confirmed = await messageConform(
        "确认删除账号“" + account.username + "”？",
      );
      if (!confirmed) {
        return;
      }
      try {
        const result = await deleteAccount(account.userId);
        if (result.code !== 0) {
          this.notice = result.msg;
          return;
        }
        await this.query();
      } catch (error) {
        this.notice = "删除失败";
      }
    },
    formatCoins: coinAmount,
  },
};
</script>
