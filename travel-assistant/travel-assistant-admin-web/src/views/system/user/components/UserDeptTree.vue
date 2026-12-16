<template>
  <el-card shadow="never" class="dept-panel" :class="{ 'dept-panel--compact': collapsible }">
    <button
      v-if="collapsible"
      type="button"
      class="dept-panel__toggle"
      :aria-expanded="expanded"
      @click="expanded = !expanded"
    >
      部门筛选
      <span>{{ deptId == null ? "全部部门" : selectedDeptName }}</span>
      <el-icon>
        <ArrowUp v-if="expanded" />
        <ArrowDown v-else />
      </el-icon>
    </button>

    <div v-show="!collapsible || expanded">
      <el-input v-model="deptName" placeholder="部门名称" clearable>
        <template #prefix>
          <el-icon><Search /></el-icon>
        </template>
      </el-input>

      <el-tree
        ref="deptTreeRef"
        class="mt-2"
        :data="deptList"
        :props="{ children: 'children', label: 'label', disabled: '' }"
        :expand-on-click-node="false"
        :filter-node-method="handleFilter"
        default-expand-all
        @node-click="handleNodeClick"
      />
    </div>
  </el-card>
</template>

<script setup lang="ts">
import DeptAPI from "@/api/system/dept";
const props = defineProps({
  collapsible: Boolean,
  modelValue: {
    type: [String, Number],
    default: undefined,
  },
});

const deptList = ref<OptionItem[]>(); // 部门列表
const deptTreeRef = ref(); // 部门树
const deptName = ref(); // 部门名称

const expanded = ref(false);
const selectedDeptName = ref("");

const emits = defineEmits(["update:modelValue", "node-click"]);

const deptId = useVModel(props, "modelValue", emits);

watchEffect(
  () => {
    deptTreeRef.value.filter(deptName.value);
  },
  {
    flush: "post", // watchEffect会在DOM挂载或者更新之前就会触发，此属性控制在DOM元素更新后运行
  }
);

/**
 * 部门筛选
 */
function handleFilter(value: string, data: any) {
  if (!value) {
    return true;
  }
  return data.label.indexOf(value) !== -1;
}

/** 部门树节点 Click */
function handleNodeClick(data: OptionItem) {
  deptId.value = data.value;
  selectedDeptName.value = data.label;
  expanded.value = false;
  emits("node-click");
}

onBeforeMount(() => {
  DeptAPI.getOptions().then((data) => {
    deptList.value = data;
  });
});
</script>

<style scoped lang="scss">
.dept-panel.el-card {
  --el-card-border-color: var(--workspace-business-edge);
  --el-card-border-radius: var(--workspace-radius);
}

.dept-panel--compact.el-card {
  --el-card-padding: 0 14px;

  .el-tree {
    padding-bottom: 12px;
  }
}

.dept-panel__toggle {
  display: flex;
  gap: 10px;
  align-items: center;
  width: 100%;
  min-height: 44px;
  padding: 0;
  font: inherit;
  color: var(--workspace-text);
  cursor: pointer;
  background: transparent;
  border: 0;

  span {
    flex: 1;
    overflow: hidden;
    text-overflow: ellipsis;
    color: var(--workspace-accent-ink);
    text-align: right;
    white-space: nowrap;
  }
}
</style>
