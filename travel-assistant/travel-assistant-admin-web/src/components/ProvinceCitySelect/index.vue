<template>
  <div class="province-city-select" :class="{ 'is-filter': filter }">
    <el-select
      :model-value="provinceId"
      aria-label="省份"
      :placeholder="filter ? '全部省份' : '请选择省份'"
      :loading="loadingProvinces"
      :validate-event="false"
      clearable
      filterable
      @update:model-value="selectProvince"
      @visible-change="(open: boolean) => open && !provinceOptions.length && loadProvinces()"
    >
      <el-option
        v-for="province in provinceOptions"
        :key="province.id"
        :value="String(province.id)"
        :label="province.name"
      />
    </el-select>
    <el-select
      :model-value="modelValue"
      aria-label="城市"
      :placeholder="!provinceId ? '请先选择省份' : filter ? '全部城市' : '请选择城市'"
      :disabled="!provinceId"
      :loading="loadingCities"
      no-data-text="暂无市级行政区划"
      clearable
      filterable
      @update:model-value="selectCity"
      @visible-change="(open: boolean) => open && !cities.length && !loadingCities && loadCities()"
    >
      <el-option v-for="city in cities" :key="city.value" v-bind="city" />
    </el-select>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, shallowRef, watch } from "vue";
import DistrictAPI from "@/api/system/district";
import type { DistrictItem } from "@/types/api";

const props = defineProps<{
  provinceId?: string;
  modelValue?: string;
  provinces?: DistrictItem[];
  filter?: boolean;
}>();
const emit = defineEmits<{
  "update:provinceId": [value?: string];
  "update:modelValue": [value?: string];
  change: [];
}>();

interface City {
  label: string;
  value: string;
}

const loadedProvinces = shallowRef<DistrictItem[]>([]);
const provinceOptions = computed(() => props.provinces ?? loadedProvinces.value);
const cities = shallowRef<City[]>([]);
const loadingProvinces = ref(false);
const loadingCities = ref(false);
let revision = 0;

async function loadProvinces() {
  if (props.provinces || loadingProvinces.value) return;
  loadingProvinces.value = true;
  try {
    loadedProvinces.value = await DistrictAPI.getList({ parentId: 0, level: 1 });
  } catch {
    loadedProvinces.value = [];
  } finally {
    loadingProvinces.value = false;
  }
}

function selectProvince(value?: string) {
  if (value === props.provinceId) return;
  emit("update:modelValue", undefined);
  emit("update:provinceId", value || undefined);
  emit("change");
}

function selectCity(value?: string) {
  emit("update:modelValue", value || undefined);
  emit("change");
}

async function loadCities() {
  const current = ++revision;
  const { provinceId } = props;
  cities.value = [];
  loadingCities.value = false;
  if (!provinceId) return;
  loadingCities.value = true;
  try {
    const rows = await DistrictAPI.getList({ parentId: Number(provinceId), level: 2 });
    if (current === revision) {
      cities.value = rows.map((city) => ({ label: city.name!, value: String(city.id) }));
    }
  } catch {
    // 请求拦截器已提示错误。重开城市选择器时允许重试。
    if (current === revision) cities.value = [];
  } finally {
    if (current === revision) loadingCities.value = false;
  }
}

void loadProvinces();
watch(() => props.provinceId, loadCities, { immediate: true });
onBeforeUnmount(() => revision++);
defineExpose({
  hasCity: (id: string) => cities.value.some((city) => city.value === id),
});
</script>

<style scoped>
.province-city-select {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
  width: 100%;
  min-width: 0;
}

.province-city-select.is-filter {
  width: min(328px, 70vw);
}

@media (max-width: 520px) {
  .province-city-select {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
