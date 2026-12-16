<template>
  <div class="dashboard-container">
    <section class="workspace-summary" aria-labelledby="workspace-heading">
      <div class="workspace-welcome">
        <div class="workspace-welcome__copy">
          <h1 id="workspace-heading" :title="greetings">{{ greetings }}</h1>
          <p class="workspace-welcome__greeting">
            <el-icon aria-hidden="true"><Calendar /></el-icon>
            <span>{{ currentDateLabel }}</span>
          </p>
        </div>
        <img
          class="workspace-welcome__art"
          src="@/assets/images/operations-workspace-hero.webp"
          alt=""
          width="470"
          height="270"
          fetchpriority="high"
        />
        <el-popover trigger="click" placement="bottom-end" :width="216">
          <template #reference>
            <button class="workspace-welcome__help" type="button" aria-label="帮助与资源">
              <el-icon aria-hidden="true"><QuestionFilled /></el-icon>
              <span>帮助与资源</span>
            </button>
          </template>
          <nav aria-label="项目资源" class="workspace-resources">
            <a
              v-for="resource in projectResources"
              :key="resource.href"
              class="workspace-resource"
              :href="resource.href"
              target="_blank"
              rel="noopener noreferrer"
            >
              <span :class="resource.icon" aria-hidden="true" />
              {{ resource.label }}
              <small>{{ resource.category }}</small>
              <el-icon aria-hidden="true"><TopRight /></el-icon>
            </a>
          </nav>
        </el-popover>
      </div>

      <div class="workspace-metrics" aria-label="关键指标">
        <article
          v-for="metric in summaryMetrics"
          :key="metric.key"
          class="workspace-panel workspace-metric"
          :style="{ '--metric-color': metric.color }"
        >
          <span class="workspace-metric__icon" aria-hidden="true">
            <el-icon><component :is="metric.icon" /></el-icon>
          </span>
          <div class="workspace-metric__body">
            <div class="workspace-metric__label">{{ metric.label }}</div>
            <el-skeleton-item
              v-if="metric.key !== 'online' && visitStatsLoading"
              variant="text"
              class="workspace-metric__placeholder"
            />
            <strong v-else class="workspace-metric__value">
              {{ metric.value == null ? "—" : metricFormat(metric.value) }}
            </strong>
            <div v-if="metric.key === 'online'" class="workspace-metric__meta">
              <span :class="isConnected ? 'workspace-metric__up' : 'workspace-metric__offline'">
                <el-icon><component :is="isConnected ? Connection : Warning" /></el-icon>
                {{ isConnected ? "已连接" : "未连接" }}
              </span>
              <time v-if="formattedTime" :title="'更新时间 ' + formattedTime">
                {{ formattedTime }}
              </time>
            </div>
            <div v-else class="workspace-metric__meta">
              <span>{{ metric.caption }}</span>
              <span
                v-if="metric.growth != null && !visitStatsLoading"
                :class="computeGrowthRateClass(metric.growth)"
              >
                <el-icon v-if="metric.growth !== 0">
                  <component :is="metric.growth > 0 ? Top : Bottom" />
                </el-icon>
                {{ metric.growth === 0 ? "持平" : formatGrowthRate(metric.growth) }}
              </span>
            </div>
          </div>
          <el-tooltip :content="metric.hint" placement="top">
            <span class="workspace-metric__info" aria-hidden="true"><InfoFilled /></span>
          </el-tooltip>
        </article>
      </div>
    </section>

    <div class="workspace-row workspace-detail workspace-enter">
      <section class="workspace-panel workspace-trend" aria-labelledby="workspace-trend-heading">
        <div class="workspace-panel__head">
          <div class="workspace-trend__heading">
            <h2 id="workspace-trend-heading" class="workspace-panel__title">访问趋势</h2>
            <span class="workspace-panel__hint">
              {{ trendDateLabel }}
            </span>
          </div>
          <el-radio-group v-model="trendDays" size="small" aria-label="统计周期">
            <el-radio-button label="近7天" :value="7" />
            <el-radio-button label="近30天" :value="30" />
          </el-radio-group>
        </div>
        <ECharts
          v-if="trendOptions"
          :options="trendOptions"
          height="var(--workspace-detail-height)"
        />
        <div v-else class="workspace-empty" role="status">
          {{ trendLoading ? "正在加载趋势…" : trendFailed ? "访问趋势加载失败" : "暂无访问数据" }}
          <el-button v-if="trendFailed" type="primary" link @click="refreshTrend++">重试</el-button>
        </div>
      </section>

      <section
        class="workspace-panel workspace-notices"
        aria-labelledby="workspace-notices-heading"
      >
        <div class="workspace-panel__head">
          <h2 id="workspace-notices-heading" class="workspace-panel__title">未读公告</h2>
          <router-link class="workspace-notices__more" :to="{ name: 'MyNotice' }">
            全部通知
            <el-icon aria-hidden="true"><Right /></el-icon>
          </router-link>
        </div>
        <ul v-if="notices.length" class="workspace-notices__list">
          <li v-for="item in notices" :key="item.id">
            <span :title="item.title">{{ item.title }}</span>
            <time v-if="item.publishTime" :title="String(item.publishTime)">
              {{ dayjs(item.publishTime).format("MM-DD") }}
            </time>
          </li>
        </ul>
        <div v-else class="workspace-empty" role="status">
          <el-icon
            v-if="!noticesLoading && !noticesFailed"
            class="workspace-notices__empty-icon"
            aria-hidden="true"
          >
            <Message />
          </el-icon>
          {{ noticesLoading ? "正在加载公告…" : noticesFailed ? "公告加载失败" : "暂无未读公告" }}
          <el-button v-if="noticesFailed" type="primary" link @click="fetchList">重试</el-button>
        </div>
      </section>
    </div>

    <div class="workspace-row workspace-secondary workspace-enter">
      <section class="workspace-panel" aria-labelledby="workspace-shortcuts-heading">
        <div class="workspace-panel__head">
          <h2 id="workspace-shortcuts-heading" class="workspace-panel__title">常用功能</h2>
        </div>
        <nav v-if="shortcuts.length" class="workspace-shortcuts" aria-label="常用功能">
          <router-link
            v-for="page in shortcuts"
            :key="page.to.path"
            :to="page.to"
            :title="page.title"
          >
            <span class="workspace-shortcuts__icon" aria-hidden="true">
              <el-icon v-if="page.icon.startsWith('el-icon-')">
                <component :is="page.icon.slice(8)" />
              </el-icon>
              <span v-else :class="`i-svg:${page.icon}`" />
            </span>
            <span>{{ page.title }}</span>
          </router-link>
        </nav>
        <div v-else class="workspace-empty">暂无可用功能</div>
      </section>

      <section class="workspace-panel" aria-labelledby="workspace-recent-heading">
        <div class="workspace-panel__head">
          <h2 id="workspace-recent-heading" class="workspace-panel__title">最近访问</h2>
        </div>
        <nav v-if="recent.length" class="workspace-recent" aria-label="最近访问">
          <router-link v-for="page in recent" :key="page.to.path" :to="page.to" :title="page.title">
            <el-icon aria-hidden="true"><Clock /></el-icon>
            <span>{{ page.title }}</span>
          </router-link>
        </nav>
        <div v-else class="workspace-empty">暂未访问其他页面</div>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { dayjs } from "element-plus";
import { computed, ref, shallowRef, watch } from "vue";
import type { EChartsCoreOption } from "echarts/core";
import {
  Bottom,
  Calendar,
  Clock,
  Connection,
  DataAnalysis,
  InfoFilled,
  Message,
  Monitor,
  PieChart,
  QuestionFilled,
  Right,
  Top,
  TopRight,
  User,
  View,
  Warning,
} from "@element-plus/icons-vue";
import { useNow, usePreferredReducedMotion, useTransition } from "@vueuse/core";
import StatisticsAPI from "@/api/system/statistics";
import type { VisitStatsDetail, VisitTrendDetail } from "@/types/api";
import { useAppStore, useUserStore, useSettingsStore, useTenantStore } from "@/store";
import { ThemeMode } from "@/enums";
import { formatGrowthRate } from "@/utils";
import { useOnlineCount } from "@/composables";
import { useUnreadNotices } from "@/components/NoticeDropdown/useNotice";
import { useDashboardPages } from "./useDashboardPages";

defineOptions({ name: "Dashboard", inheritAttrs: false });

const user = useUserStore();
const tenant = useTenantStore();
const app = useAppStore();
const settings = useSettingsStore();
const {
  list: notices,
  loading: noticesLoading,
  failed: noticesFailed,
  fetchList,
} = useUnreadNotices();
const { shortcuts, recent } = useDashboardPages();
const { onlineUserCount, lastUpdateTime, isConnected } = useOnlineCount();
const formattedTime = computed(() =>
  isConnected.value && lastUpdateTime.value ? dayjs(lastUpdateTime.value).format("HH:mm:ss") : ""
);

const now = useNow({ interval: 60000 });
const today = computed(() => dayjs(now.value).format("YYYY-MM-DD"));
const currentDateLabel = computed(
  () => dayjs(now.value).format("YYYY年M月D日") + " 星期" + "日一二三四五六"[now.value.getDay()]
);
const greetings = computed(() => {
  const hours = now.value.getHours();
  const nickname = user.userInfo.nickname;
  const period = hours < 6 || hours >= 18 ? "晚上好" : hours < 12 ? "上午好" : "下午好";
  return nickname ? `${period}，${nickname}` : period;
});

const account = computed(() => [user.userInfo.userId, tenant.currentTenantId]);
const stats = shallowRef<VisitStatsDetail>();
const visitStatsLoading = ref(false);
watch(
  [account, today],
  async (_, __, onCleanup) => {
    let stale = false;
    onCleanup(() => {
      stale = true;
    });
    stats.value = undefined;
    visitStatsLoading.value = user.userInfo.userId != null;
    if (!visitStatsLoading.value) return;
    try {
      const data = await StatisticsAPI.getVisitOverview();
      if (!stale) stats.value = data;
    } catch {
      // 请求失败时保留占位符，不能把未获取的指标显示成 0。
    } finally {
      if (!stale) visitStatsLoading.value = false;
    }
  },
  { immediate: true }
);

const motion = usePreferredReducedMotion();
function useCount(key: keyof VisitStatsDetail) {
  const source = computed(() => stats.value?.[key]);
  const animated = useTransition(
    computed(() => Number(source.value ?? 0)),
    {
      duration: 600,
      disabled: computed(() => motion.value === "reduce" || source.value == null),
    }
  );
  return computed(() => (source.value == null ? null : Math.round(animated.value)));
}

const displayPv = useCount("todayPvCount");
const displayUv = useCount("todayUvCount");
const displayTotalPv = useCount("totalPvCount");
const displayTotalUv = useCount("totalUvCount");
const metricFormat = new Intl.NumberFormat("zh-CN").format;
const visitPvShare = computed(() => {
  const data = stats.value;
  if (!data || data.todayPvCount == null || !data.totalPvCount) return null;
  return Math.min(100, (data.todayPvCount / data.totalPvCount) * 100);
});
function computeGrowthRateClass(rate: number) {
  return rate > 0 ? "workspace-metric__up" : rate < 0 ? "workspace-metric__offline" : "";
}

const summaryMetrics = computed(() => [
  {
    key: "dailyPv",
    label: "今日浏览量",
    value: displayPv.value,
    growth: stats.value?.pvGrowthRate,
    caption: stats.value?.pvGrowthRate != null ? "较昨日" : "",
    hint: "今日页面浏览量（PV）",
    icon: View,
    color: "#245dd9",
  },
  {
    key: "dailyUv",
    label: "今日访客数",
    value: displayUv.value,
    growth: stats.value?.uvGrowthRate,
    caption: stats.value?.uvGrowthRate != null ? "较昨日" : "",
    hint: "今日独立访客数（UV）",
    icon: User,
    color: "#0a947c",
  },
  {
    key: "online",
    label: "在线用户",
    value: formattedTime.value ? onlineUserCount.value : null,
    hint: "实时在线用户及连接状态",
    icon: Monitor,
    color: "#6559c7",
  },
  {
    key: "totalUv",
    label: "累计访客数",
    value: displayTotalUv.value,
    caption: "独立访客 UV",
    hint: "累计独立访客数（UV）",
    icon: DataAnalysis,
    color: "#1184ad",
  },
  {
    key: "totalPv",
    label: "累计浏览量",
    value: displayTotalPv.value,
    caption:
      visitPvShare.value == null ? "页面浏览 PV" : `今日占比 ${visitPvShare.value.toFixed(1)}%`,
    hint: "累计页面浏览量（PV），今日占比为今日浏览量占总浏览量的比例",
    icon: PieChart,
    color: "#1c65ca",
  },
]);

const projectResources = [
  {
    category: "仓库",
    label: "Gitee",
    icon: "i-svg:gitee",
    href: "https://gitee.com/youlaiorg/vue3-element-admin",
  },
  {
    category: "仓库",
    label: "GitHub",
    icon: "i-svg:github",
    href: "https://github.com/youlaitech/vue3-element-admin",
  },
  {
    category: "仓库",
    label: "GitCode",
    icon: "i-svg:gitcode",
    href: "https://gitcode.com/youlai/vue3-element-admin",
  },
  {
    category: "文档",
    label: "掘金",
    icon: "i-svg:juejin",
    href: "https://juejin.cn/post/7228990409909108793",
  },
  {
    category: "文档",
    label: "CSDN",
    icon: "i-svg:csdn",
    href: "https://youlai.blog.csdn.net/article/details/130191394",
  },
  {
    category: "文档",
    label: "博客园",
    icon: "i-svg:cnblogs",
    href: "https://www.cnblogs.com/haoxianrui/p/17331952.html",
  },
  {
    category: "视频",
    label: "Bilibili",
    icon: "i-svg:bilibili",
    href: "https://www.bilibili.com/video/BV1eFUuYyEFj",
  },
  {
    category: "项目",
    label: "开源主页",
    icon: "i-svg:github",
    href: "https://github.com/youlaitech",
  },
  {
    category: "项目",
    label: "版本记录",
    icon: "i-svg:gitee",
    href: "https://gitee.com/youlaiorg/vue3-element-admin/releases",
  },
];

const trendDays = ref(7);
const trendRange = computed(() => ({
  startDate: dayjs(today.value)
    .subtract(trendDays.value - 1, "day")
    .format("YYYY-MM-DD"),
  endDate: today.value,
}));
const trend = shallowRef<VisitTrendDetail>();
const trendDateLabel = computed(() => {
  const dates = trend.value?.dates;
  if (dates?.length) return `${dates[0]} 至 ${dates[dates.length - 1]}`;
  return `${trendRange.value.startDate} 至 ${trendRange.value.endDate}`;
});
const trendLoading = ref(false);
const trendFailed = ref(false);
const refreshTrend = ref(0);

watch(
  [account, trendRange, refreshTrend],
  async (_, __, onCleanup) => {
    let stale = false;
    onCleanup(() => {
      stale = true;
    });
    trend.value = undefined;
    trendFailed.value = false;
    trendLoading.value = user.userInfo.userId != null;
    if (!trendLoading.value) return;
    try {
      const data = await StatisticsAPI.getVisitTrend(trendRange.value);
      if (!stale) trend.value = data;
    } catch {
      if (!stale) trendFailed.value = true;
    } finally {
      if (!stale) trendLoading.value = false;
    }
  },
  { immediate: true }
);

const trendOptions = computed<EChartsCoreOption | undefined>(() => {
  const data = trend.value;
  if (!data?.dates?.length || !data.pvList?.length) return;
  const dark = settings.theme === ThemeMode.DARK;
  const color = dark ? "#b1c4de" : "#62728a";
  const gridColor = dark ? "#344862" : "#e6edf6";
  const fontSize = app.size === "large" ? 13 : app.size === "small" ? 11 : 12;
  const pvColor = dark ? "#76aaff" : "#2463db";
  const secondaryColor = dark ? "#58d5c2" : "#139d94";
  // 部分服务端只提供独立 IP；不把 IP 的统计值标成 UV。
  const useUv = !!data.uvList?.length;
  return {
    animation: motion.value !== "reduce",
    animationDuration: 420,
    tooltip: { trigger: "axis", confine: true },
    legend: {
      bottom: 0,
      itemWidth: 14,
      itemHeight: 7,
      itemGap: 24,
      textStyle: { color, fontSize },
    },
    grid: { left: 6, right: 21, top: 12, bottom: 32, containLabel: true },
    xAxis: {
      type: "category",
      data: data.dates,
      boundaryGap: false,
      axisTick: { show: false },
      axisLine: { lineStyle: { color: gridColor } },
      axisLabel: { color, fontSize, formatter: (date: string) => date.slice(5) },
    },
    yAxis: {
      type: "value",
      minInterval: 1,
      splitNumber: 4,
      axisLabel: { color, fontSize },
      splitLine: { lineStyle: { color: gridColor, type: "dashed" } },
    },
    series: [
      {
        name: "浏览量 (PV)",
        type: "line",
        data: data.pvList,
        smooth: true,
        showSymbol: false,
        itemStyle: { color: pvColor },
        areaStyle: {
          color: {
            type: "linear",
            x: 0,
            y: 0,
            x2: 0,
            y2: 1,
            colorStops: [
              { offset: 0, color: "rgba(46, 113, 239, 0.26)" },
              { offset: 1, color: "rgba(46, 113, 239, 0.015)" },
            ],
          },
        },
      },
      {
        name: useUv ? "访客数 (UV)" : "独立 IP",
        type: "line",
        data: useUv ? data.uvList : data.ipList,
        smooth: true,
        showSymbol: false,
        itemStyle: { color: secondaryColor },
      },
    ],
  };
});
</script>

<style lang="scss" scoped>
@use "@/views/dashboard/workspace-dashboard";
</style>
