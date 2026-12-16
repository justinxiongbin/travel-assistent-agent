import { computed, ref, shallowRef, watch, type Ref } from "vue";
import { hasPerm } from "@/utils/auth";
import TravelKnowledgeBaseAPI from "@/api/travel/knowledge-base";
import type { TravelKnowledgeBaseItem } from "@/types/api";

export function useTravelBases(canList: Ref<boolean>) {
  const canReadBases = computed(() => canList.value && hasPerm("travel:knowledge-base:list"));
  const bases = shallowRef<TravelKnowledgeBaseItem[]>([]);
  const loadingBases = ref(false);
  let request = 0;

  async function loadBases(open: boolean) {
    if (!open || !canReadBases.value || loadingBases.value) return;
    const current = ++request;
    loadingBases.value = true;
    try {
      const items: TravelKnowledgeBaseItem[] = [];
      let curPage = 1;
      while (current === request && canReadBases.value) {
        const { data, page } = await TravelKnowledgeBaseAPI.getPage({ curPage, pageSize: 100 });
        items.push(...data);
        if (!data.length || items.length >= (page?.total ?? 0)) break;
        curPage++;
      }
      if (current === request && canReadBases.value) bases.value = items;
    } catch {
      if (current === request) bases.value = [];
    } finally {
      if (current === request) loadingBases.value = false;
    }
  }

  watch(canReadBases, (allowed) => {
    if (!allowed) {
      request++;
      loadingBases.value = false;
      bases.value = [];
    }
  });
  return { canReadBases, bases, loadingBases, loadBases };
}
