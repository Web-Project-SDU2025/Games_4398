<template>
  <span ref="windowElement" class="marquee-window" :class="{ 'is-overflowing': distance > 0 }" :style="motionStyle">
    <span ref="textElement" class="marquee-text">{{ text }}</span>
  </span>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from "vue";

defineProps({ text: { type: String, required: true } });

// 文字按固定阅读速度移动，短距离也会留出阅读时间
const PIXELS_PER_SECOND = 24;
// 即使文字只超出几个像素，单程也至少持续三秒
const MINIMUM_SECONDS = 3;
const windowElement = ref(null);
const textElement = ref(null);
const distance = ref(0);
let observer = null;

// 测量文字超出可视区域的距离，尺寸变化或字体加载后重新计算
function measure() {
  const width = windowElement.value.clientWidth;
  const textWidth = textElement.value.scrollWidth;
  distance.value = 0;
  if (width > 0 && textWidth > width) {
    distance.value = textWidth - width;
  }
}

// 把移动距离和时长交给样式，来回滚动时两端都稍作停留
function readMotionStyle() {
  const seconds = Math.max(MINIMUM_SECONDS, distance.value / PIXELS_PER_SECOND);
  return { "--marquee-end": -distance.value + "px", "--marquee-duration": seconds + "s" };
}

// 同时观察容器和文字，兼容窗口缩放与账号名称变更
function observeSize() {
  measure();
  observer = new ResizeObserver(measure);
  observer.observe(windowElement.value);
  observer.observe(textElement.value);
}

// 离开顶栏后释放尺寸监听
function stopObserving() {
  if (observer) observer.disconnect();
}

const motionStyle = computed(readMotionStyle);
onMounted(observeSize);
onBeforeUnmount(stopObserving);
</script>
