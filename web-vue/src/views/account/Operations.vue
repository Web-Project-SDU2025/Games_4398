<template>
  <section class="game-page operations-page">
    <h1>运营工作台</h1>
    <nav class="operations-links" aria-label="管理业务">
      <RouterLink to="/GameCatalog?view=manage">游戏资料管理</RouterLink>
      <RouterLink to="/BlockcoinManage">订单与字块币管理</RouterLink>
      <RouterLink to="/RecordManage">游玩记录管理</RouterLink>
      <RouterLink to="/AccountManage">账户与权限管理</RouterLink>
    </nav>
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
      <div class="operations-panels">
        <section class="operations-panel">
          <h2>每日游玩</h2>
          <ul class="operations-chart">
            <li v-for="day in report.daily" :key="day.day">
              <time :datetime="day.day">{{ day.day.slice(5) }}</time>
              <div>
                <span>{{ day.plays }} 次 · {{ day.players }} 人</span>
                <meter min="0" :max="dailyMaximum" :value="day.plays" :aria-label="day.day + '游玩次数'" />
              </div>
            </li>
          </ul>
        </section>
        <section class="operations-panel">
          <h2>游戏热度</h2>
          <p v-if="report.ranking.length === 0">该时段暂无游玩记录</p>
          <ol v-else class="operations-ranking">
            <li v-for="(game, index) in report.ranking" :key="index">
              <span>{{ game.name }}</span><strong>{{ game.plays }} 次</strong>
            </li>
          </ol>
        </section>
        <section class="operations-panel operations-monitor">
          <h2>本次启动的系统监控</h2>
          <dl class="operations-totals">
            <div><dt>已处理接口请求</dt><dd>{{ report.monitor.requests }}</dd></div>
            <div><dt>服务端错误</dt><dd>{{ report.monitor.failures }}</dd></div>
            <div><dt>运行时长</dt><dd>{{ report.monitor.seconds }} 秒</dd></div>
          </dl>
        </section>
      </div>
    </div>
  </section>
</template>

<script>
import { generalRequest } from "../../services/genServ.js";
import { useAppStore } from "../../stores/app.js";

// 工作台查询权限由后端检查，页面只负责日期筛选和展示
const REPORT_PATH = "/api/admin/operations/report";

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
  // 新开工作台默认读取服务端设定的最近日期
  data: function operationsState() {
    return { startDate: "", endDate: "", report: null, loading: false, notice: "" };
  },
  computed: {
    // 统一图表比例，全部为零时保持有效刻度
    dailyMaximum: function dailyMaximum() {
      let maximum = 1;
      for (const day of this.report.daily) {
        maximum = Math.max(maximum, day.plays);
      }
      return maximum;
    },
    // 将数据库累计秒数转换成易读的分钟数
    durationMinutes: function durationMinutes() {
      const minutes = this.report.activity.duration / 60;
      return minutes.toFixed(1);
    },
  },
  // 首次进入时加载统计区间和监控快照
  created: function loadInitialReport() {
    this.loadReport();
  },
  methods: {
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
