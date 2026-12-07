<template>
  <div class="operations-charts">
    <section class="operations-panel">
      <h2>每日游玩趋势</h2>
      <VChart v-if="daily.length" class="operations-plot" :option="trend" autoresize aria-label="每日游玩次数与玩家人数" />
      <p v-else class="chart-status">该时段暂无游玩数据</p>
    </section>
    <section class="operations-panel">
      <h2>游戏热度排行</h2>
      <VChart v-if="ranking.length" class="operations-plot" :option="popularity" autoresize aria-label="按游玩次数排列的游戏" />
      <p v-else class="chart-status">该时段暂无游玩记录</p>
    </section>
    <section class="operations-panel">
      <h2>当前账户构成</h2>
      <VChart v-if="roles.length" class="operations-plot" :option="composition" autoresize aria-label="各角色的账户数量和占比" />
      <p v-else role="status" class="chart-status">{{ roleNotice || '暂无账户数据' }}</p>
    </section>
  </div>
</template>

<script>
import { use } from "echarts/core";
import { LineChart, BarChart, PieChart } from "echarts/charts";
import { GridComponent, LegendComponent, TooltipComponent, AriaComponent } from "echarts/components";
import { CanvasRenderer } from "echarts/renderers";
import VChart from "vue-echarts";

// 坐标轴预留标签空间，容器宽度随工作区变化
const GRID = { top: 42, right: 20, bottom: 12, left: 10, containLabel: true };
use([LineChart, BarChart, PieChart, GridComponent, LegendComponent, TooltipComponent, AriaComponent, CanvasRenderer]);

// 三张图共享游戏厅的主题颜色和读屏说明
function chartBase() {
  const shell = document.querySelector(".desktop-shell") || document.documentElement;
  const styles = getComputedStyle(shell);
  const colors = [];
  for (const token of ["--color-accent", "--color-success", "--color-amber"]) {
    colors.push(styles.getPropertyValue(token).trim());
  }
  const ink = styles.getPropertyValue("--color-muted").trim();
  return {
    animation: false,
    aria: { enabled: true },
    color: colors,
    textStyle: { color: ink },
    legend: { top: 0, textStyle: { color: ink } },
    tooltip: { trigger: "item", confine: true, renderMode: "richText" },
  };
}

// 从报表逐日数据绘制两条折线，日期筛选后自动更新
function trend() {
  const dates = [];
  const plays = [];
  const players = [];
  for (const day of this.daily) {
    dates.push(day.day.slice(5));
    plays.push(day.plays);
    players.push(day.players);
  }
  const chart = chartBase();
  chart.tooltip.trigger = "axis";
  chart.grid = GRID;
  chart.xAxis = { type: "category", data: dates, axisLabel: { hideOverlap: true } };
  chart.yAxis = { type: "value", minInterval: 1, splitLine: { lineStyle: { opacity: 0.15 } } };
  chart.series = [
    { name: "游玩次数", type: "line", data: plays, symbol: "circle", symbolSize: 6 },
    { name: "玩家人数", type: "line", data: players, symbol: "diamond", lineStyle: { type: "dashed" } },
  ];
  return chart;
}

// 根据后端已经排好的游戏顺序绘制横向条形图
function popularity() {
  const names = [];
  const counts = [];
  for (const game of this.ranking) {
    names.push(game.name);
    counts.push(game.plays);
  }
  const chart = chartBase();
  chart.grid = { top: 12, right: 36, bottom: 12, left: 10, containLabel: true };
  chart.legend.show = false;
  chart.xAxis = { type: "value", minInterval: 1, splitLine: { lineStyle: { opacity: 0.15 } } };
  chart.yAxis = { type: "category", inverse: true, data: names, axisLabel: { width: 80, overflow: "truncate", interval: 0 } };
  chart.series = [{ name: "游玩次数", type: "bar", data: counts, barMaxWidth: 22, label: { show: true, position: "right", color: chart.textStyle.color } }];
  return chart;
}

// 账户统计取当前快照，在图例和悬浮提示中标出各个角色
function composition() {
  const chart = chartBase();
  chart.legend = { bottom: 0, type: "scroll", textStyle: chart.textStyle };
  chart.tooltip.formatter = "{b}：{c} 个（{d}%）";
  // 百分比放在圆环两侧，用短引导线指向扇区，窄色带也能看清数值
  chart.series = [{
    type: "pie",
    radius: ["38%", "58%"],
    center: ["50%", "44%"],
    data: this.roles,
    label: { position: "outside", formatter: "{d}%", color: chart.textStyle.color, bleedMargin: 4 },
    labelLine: { length: 6, length2: 5 },
    stillShowZeroSum: false,
  }];
  return chart;
}

export default {
  components: { VChart: VChart },
  props: {
    daily: { type: Array, required: true },
    ranking: { type: Array, required: true },
    roles: { type: Array, required: true },
    roleNotice: { type: String, required: true },
  },
  computed: { trend: trend, popularity: popularity, composition: composition },
};
</script>
