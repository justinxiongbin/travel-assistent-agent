<template>
  <el-dropdown
    trigger="click"
    :placement="inSettings ? 'bottom-end' : 'bottom'"
    :teleported="!inSettings"
    @command="handleLanguageChange"
  >
    <button
      v-if="inSettings"
      type="button"
      class="language-trigger workspace-preference-trigger"
      :aria-label="t('langSelect.tooltip')"
    >
      {{ currentLanguage }}
      <el-icon aria-hidden="true"><ArrowDown /></el-icon>
    </button>
    <div v-else class="i-svg:language" :class="size" />
    <template #dropdown>
      <el-dropdown-menu>
        <el-dropdown-item
          v-for="item in langOptions"
          :key="item.value"
          :disabled="appStore.language === item.value"
          :aria-current="appStore.language === item.value ? 'true' : undefined"
          :command="item.value"
        >
          {{ item.label }}
        </el-dropdown-item>
      </el-dropdown-menu>
    </template>
  </el-dropdown>
</template>

<script setup lang="ts">
import { ArrowDown } from "@element-plus/icons-vue";
import { useAppStore } from "@/store/modules/app";
import { LanguageEnum } from "@/enums/settings";

defineProps({
  size: {
    type: String,
    required: false,
  },
  inSettings: Boolean,
});

const langOptions = [
  { label: "中文", value: LanguageEnum.ZH_CN },
  { label: "English", value: LanguageEnum.EN },
];

const appStore = useAppStore();
const { locale, t } = useI18n();
const currentLanguage = computed(
  () =>
    langOptions.find((item) => item.value === appStore.language)?.label ?? t("langSelect.tooltip")
);

/**
 * 处理语言切换
 *
 * @param lang 语言（zh-cn、en）
 */
function handleLanguageChange(lang: string) {
  locale.value = lang;
  appStore.changeLanguage(lang);

  ElMessage.success(t("langSelect.message.success"));
}
</script>
