<template>
  <section class="game-page operations-page">
    <header class="operations-heading">
      <h1>运营工作台</h1>
      <nav class="operations-links" aria-label="管理业务">
        <RouterLink to="/GameCatalog?view=manage">游戏资料管理</RouterLink>
        <RouterLink to="/BlockcoinManage">订单与字块币管理</RouterLink>
        <RouterLink to="/RecordManage">游玩记录管理</RouterLink>
        <RouterLink to="/AccountManage">账户与权限管理</RouterLink>
      </nav>
    </header>
    <form class="game-toolbar" @submit.prevent="loadReport">
      <label>开始日期<input v-model="startDate" type="date" /></label>
      <label>结束日期<input v-model="endDate" type="date" /></label>
      <button type="submit" :disabled="loading">查询</button>
    </form>
    <p v-if="notice" role="status">{{ notice }}</p>
    <div v-if="report" :aria-busy="loading">
      <dl class="operations-totals">
        <div><dt>已支付订单</dt><dd>{{ report.ledger.orders }}</dd></div>
        <div><dt>字块币收入</dt><dd>{{ report.ledger.income }} BC</dd></div>
        <div><dt>字块币支出</dt><dd>{{ report.ledger.expense }} BC</dd></div>
        <div><dt>游玩次数</dt><dd>{{ report.activity.plays }}</dd></div>
        <div><dt>游玩人数</dt><dd>{{ report.activity.players }}</dd></div>
        <div><dt>累计游玩</dt><dd>{{ durationMinutes }} 分钟</dd></div>
      </dl>
      <OperationsCharts :daily="report.daily" :ranking="report.ranking" :roles="roles" :role-notice="roleNotice" />
      <div class="operations-panels">
        <section class="operations-panel operations-monitor">
          <h2>本次启动的系统监控</h2>
          <dl class="operations-gauges operations-totals">
            <div><dt>已处理接口请求</dt><dd>{{ report.monitor.requests }}</dd></div>
            <div><dt>服务端错误</dt><dd>{{ report.monitor.failures }}</dd></div>
            <div><dt>运行时长</dt><dd>{{ report.monitor.seconds }} 秒</dd></div>
            <div>
              <dt>JVM 堆内存使用率</dt>
              <dd v-if="validMetric(report.monitor.heapPercent)">{{ report.monitor.heapPercent.toFixed(1) }}%</dd>
              <dd v-else>暂无数据</dd>
              <meter v-if="validMetric(report.monitor.heapPercent)" aria-label="堆内存使用率" min="0" max="100" :value="report.monitor.heapPercent" />
              <small v-if="validMetric(report.monitor.heapUsedBytes)">已用 {{ toMiB(report.monitor.heapUsedBytes) }} MiB<template v-if="validMetric(report.monitor.heapMaxBytes)"> / 上限 {{ toMiB(report.monitor.heapMaxBytes) }} MiB</template></small>
            </div>
            <div>
              <dt>当前存活线程</dt>
              <dd v-if="validMetric(report.monitor.liveThreads)">{{ report.monitor.liveThreads }} 个</dd>
              <dd v-else>暂无数据</dd>
              <meter v-if="validMetric(report.monitor.liveThreads) && report.monitor.peakThreads > 0" aria-label="当前线程数相对启动以来峰值" min="0" :max="report.monitor.peakThreads" :value="report.monitor.liveThreads" />
              <small v-if="validMetric(report.monitor.peakThreads)">启动以来峰值 {{ report.monitor.peakThreads }} 个</small>
            </div>
            <div>
              <dt>平均接口耗时</dt>
              <dd v-if="validMetric(report.monitor.averageMillis)">{{ report.monitor.averageMillis.toFixed(1) }} ms</dd>
              <dd v-else>暂无数据</dd>
              <meter v-if="validMetric(report.monitor.averageMillis) && report.monitor.longestMillis > 0" aria-label="平均耗时相对最慢请求" min="0" :max="report.monitor.longestMillis" :value="report.monitor.averageMillis" />
              <small v-if="report.monitor.requests > 0 && validMetric(report.monitor.longestMillis)">最慢请求 {{ report.monitor.longestMillis.toFixed(1) }} ms</small>
            </div>
          </dl>
        </section>
      </div>
    </div>
  </section>
</template>

<script>
import { generalRequest } from "../../services/genServ.js";
import { useAppStore } from "../../stores/app.js";
import OperationsCharts from "../../components/OperationsCharts.vue";

// 工作台查询权限由后端检查，页面只负责日期筛选和展示
const REPORT_PATH = "/api/admin/operations/report";
// 课程原有统计接口提供当前账户的角色分布
const ACCOUNT_STATISTICS_PATH = "/api/statistics/getMainPageData";

// 只接收有限的非负数，缺失的统计值不能作为零展示
function hasCounts(group, fields) {
  if (!group) {
    return false;
  }
  for (const field of fields) {
    if (!Number.isFinite(group[field]) || group[field] < 0) {
      return false;
    }
  }
  return true;
}

// 在替换整份报表前检查日期、总量和图表行，空列表仍是有效结果
function validReport(report) {
  if (!report || typeof report.startDate !== "string" || typeof report.endDate !== "string") {
    return false;
  }
  if (!hasCounts(report.ledger, ["orders", "income", "expense"]) || !hasCounts(report.activity, ["plays", "players", "duration"])) {
    return false;
  }
  if (!hasCounts(report.monitor, ["requests", "failures", "seconds"]) || !Array.isArray(report.daily) || !Array.isArray(report.ranking)) {
    return false;
  }
  for (const day of report.daily) {
    if (!hasCounts(day, ["players", "plays"]) || typeof day.day !== "string") {
      return false;
    }
  }
  for (const game of report.ranking) {
    if (!hasCounts(game, ["plays"]) || typeof game.name !== "string") {
      return false;
    }
  }
  return true;
}

export default {
  components: { OperationsCharts: OperationsCharts },
  // 新开工作台默认读取服务端设定的最近日期
  data: function operationsState() {
    return { startDate: "", endDate: "", report: null, loading: false, notice: "", roles: [], roleNotice: "" };
  },
  computed: {
    // 将数据库累计秒数转换成易读的分钟数
    durationMinutes: function durationMinutes() {
      const minutes = this.report.activity.duration / 60;
      return minutes.toFixed(1);
    },
  },
  // 首次进入时加载统计区间和监控快照
  created: function loadInitialReport() {
    this.loadReport();
    this.loadRoles();
  },
  methods: {
    // 账户构成独立于日期范围，单独报告读取失败，其他图表仍可使用
    loadRoles: async function loadRoles() {
      const store = useAppStore();
      const token = store.userInfo.token;
      this.roleNotice = "正在读取账户统计";
      try {
        const response = await generalRequest(ACCOUNT_STATISTICS_PATH, {});
        if (token !== store.userInfo.token) return;
        if (response.code !== 0 || !response.data || !Array.isArray(response.data.userTypeList)) {
          throw new Error("账户统计格式不正确");
        }
        const roles = [];
        for (const role of response.data.userTypeList) {
          if (!hasCounts(role, ["value"]) || typeof role.name !== "string") throw new Error("角色统计格式不正确");
          if (role.value > 0) roles.push({ name: role.name || "其他角色", value: role.value });
        }
        this.roles = roles;
        this.roleNotice = "";
      } catch (error) {
        if (token === store.userInfo.token) this.roleNotice = "账户统计读取失败";
      }
    },
    // 旧版接口可能缺少个别指标，只显示实际读取到的数值
    validMetric: function validMetric(value) {
      return Number.isFinite(value) && value >= 0;
    },
    // 使用二进制兆字节展示内存，让用量与上限使用同一个单位
    toMiB: function toMiB(bytes) {
      const size = bytes / 1048576;
      return size.toFixed(1);
    },
    // 查询管理接口，显示校验或网络错误，成功后更新表单日期
    loadReport: async function loadReport() {
      if (this.loading) {
        return;
      }
      this.loading = true;
      this.notice = "正在读取运营数据";
      const store = useAppStore();
      const token = store.userInfo.token;
      const filters = { startDate: this.startDate, endDate: this.endDate };
      try {
        const result = await generalRequest(REPORT_PATH, filters);
        if (token !== store.userInfo.token) {
          return;
        }
        if (result.code !== 0) {
          this.notice = result.msg || "运营数据读取失败";
          return;
        }
        if (!validReport(result.data)) {
          this.notice = "运营数据不完整，请重新查询";
          return;
        }
        this.report = result.data;
        this.startDate = result.data.startDate;
        this.endDate = result.data.endDate;
        this.notice = "";
      } catch (error) {
        if (token === store.userInfo.token) {
          this.notice = "运营数据读取失败，请重试";
        }
      } finally {
        this.loading = false;
      }
    },
  },
};
</script>
