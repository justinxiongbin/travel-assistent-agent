<template>
  <div v-if="canList" class="app-container">
    <div class="filter-section">
      <el-form :model="queryParams" inline @submit.prevent="handleQuery">
        <el-form-item label="行程编号" prop="id">
          <el-input
            v-model.trim="queryParams.id"
            placeholder="请输入行程编号"
            inputmode="numeric"
            maxlength="19"
            clearable
          />
        </el-form-item>
        <el-form-item label="行程状态" prop="tripStatus">
          <el-select v-model="queryParams.tripStatus" placeholder="全部状态" clearable>
            <el-option
              v-for="(option, key) in statuses"
              :key="key"
              :label="option.label"
              :value="key"
            />
          </el-select>
        </el-form-item>
        <el-form-item prop="pendingOnly">
          <el-checkbox v-model="queryParams.pendingOnly">只看有待核价费用的行程</el-checkbox>
        </el-form-item>
        <el-form-item class="search-buttons">
          <el-button
            v-hasPerm="['travel:trip:list']"
            type="primary"
            icon="search"
            native-type="submit"
          >
            搜索
          </el-button>
          <el-button icon="refresh" @click="handleResetQuery">重置</el-button>
        </el-form-item>
      </el-form>
    </div>

    <el-card shadow="hover" class="table-section">
      <el-table
        v-loading="loading"
        :data="pageData"
        row-key="id"
        class="table-section__content"
        border
        highlight-current-row
      >
        <el-table-column prop="id" label="行程编号" min-width="160" />
        <el-table-column prop="tripStatus" label="行程状态" min-width="105" align="center">
          <template #default="{ row }">
            <el-tag :type="statusInfo(row.tripStatus).type">
              {{ statusInfo(row.tripStatus).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="dayCount" label="天数" min-width="80" align="right" />
        <el-table-column prop="travelerCount" label="出行人数" min-width="100" align="right" />
        <el-table-column prop="activityCount" label="活动数" min-width="90" align="right" />
        <el-table-column prop="totalEstimate" label="全程预估（元）" min-width="145" align="right">
          <template #header>
            <el-tooltip content="只合计已知和估算费用，待核价与已排除项不计入。" placement="top">
              <span>全程预估（元）</span>
            </el-tooltip>
          </template>
          <template #default="{ row }">
            {{ row.totalEstimate == null ? "暂未核算" : money.format(row.totalEstimate) }}
          </template>
        </el-table-column>
        <el-table-column label="费用项数" align="center">
          <el-table-column prop="knownCount" label="已知" min-width="80" align="right" />
          <el-table-column prop="estimatedCount" label="估算" min-width="80" align="right" />
          <el-table-column prop="pendingCount" label="待核价" min-width="90" align="right">
            <template #default="{ row }">
              <el-tag v-if="row.pendingCount > 0" type="warning">{{ row.pendingCount }}</el-tag>
              <span v-else>0</span>
            </template>
          </el-table-column>
          <el-table-column prop="excludedCount" label="已排除" min-width="90" align="right" />
        </el-table-column>
        <el-table-column prop="updateAt" label="更新时间" min-width="180" />
      </el-table>
      <pagination
        v-if="total > 0"
        v-model:total="total"
        v-model:page="queryParams.curPage"
        v-model:limit="queryParams.pageSize"
        @pagination="fetchData"
      />
    </el-card>
  </div>
  <el-empty v-else description="未获得行程查看权限" />
</template>

<script setup lang="ts">
import TravelTripAPI from "@/api/travel/trip";
import type { TravelTripStatus } from "@/types/api/travel-trip";
import { useTravelOverview } from "../useTravelOverview";

defineOptions({ name: "TravelTrip", inheritAttrs: false });

const statuses = {
  UNDATED: { label: "待定", type: "info" },
  UPCOMING: { label: "待出发", type: "primary" },
  ACTIVE: { label: "进行中", type: "success" },
  FINISHED: { label: "已结束", type: "info" },
} as const satisfies Record<TravelTripStatus, { label: string; type: string }>;
function statusInfo(key: TravelTripStatus) {
  return statuses[key] ?? { label: "—", type: "info" as const };
}
const money = new Intl.NumberFormat("zh-CN", {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

const { canList, queryParams, pageData, total, loading, fetchData, handleQuery, handleResetQuery } =
  useTravelOverview(TravelTripAPI.getPage, "travel:trip:list");
</script>
