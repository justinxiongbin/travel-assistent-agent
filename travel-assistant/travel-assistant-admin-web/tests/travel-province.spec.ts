import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { enableAutoUnmount, flushPromises, mount, type VueWrapper } from "@vue/test-utils";
import ElementPlus, { ElOption, ElSelect } from "element-plus";
import ProvinceCitySelect from "@/components/ProvinceCitySelect/index.vue";
import KnowledgeBase from "@/views/travel/knowledge-base/index.vue";
import SearchPage from "@/views/travel/search-test/index.vue";

const { request, perms, route } = vi.hoisted(() => ({
  request: vi.fn(),
  perms: new Set<string>(),
  route: { query: {} as Record<string, string> },
}));
vi.mock("@/utils/request", () => ({ default: request }));
vi.mock("@/utils/auth", () => ({ hasPerm: (name: string) => perms.has(name) }));
vi.mock("vue-router", async (original) => ({
  ...(await original<typeof import("vue-router")>()),
  useRoute: () => route,
  useRouter: () => ({ hasRoute: () => false }),
}));

const global = {
  plugins: [ElementPlus],
  stubs: { Pagination: true },
  directives: { hasPerm: () => undefined },
};
const districts = "/api/v1/districts/list";
const knowledge = "/api/v1/admin/travel-knowledge-bases";
const search = "/api/v1/admin/travel-search-test";

const provinces = [
  { id: 430000, parentId: 0, level: 1, name: "湖南省" },
  { id: 420000, parentId: 0, level: 1, name: "湖北省" },
];
const changsha = { id: 430100, parentId: 430000, level: 2, name: "长沙市" };
const wuhan = { id: 420100, parentId: 420000, level: 2, name: "武汉市" };
const row = {
  id: "23",
  provinceId: "430000",
  districtId: "430100",
  provinceName: "湖南省",
  cityName: "长沙市",
  name: "景点攻略",
  processingCount: 0,
  status: 0,
};
const page = (item: object) => ({ data: [item], page: { total: 1 } });

enableAutoUnmount(afterEach);
beforeEach(() => {
  perms.clear();
  route.query = {};
  request.mockReset().mockImplementation(async ({ url, params, method }) => {
    if (url === districts) {
      if (params.parentId === 0) return provinces;
      if (params.parentId === 430000) return [changsha];
      if (params.parentId === 420000) return [wuhan];
    }
    if (url === knowledge) return method === "post" ? "24" : page(row);
    if (url === knowledge + "/23/form") return row;
    if (url === search + "/status")
      return { enabled: true, ready: true, embeddingReady: true, collections: [] };
    if (url === search + "/query") return { matched: false, hits: [], elapsedMs: 1 };
    throw new Error("Unexpected request: " + url);
  });
});

function calls(url: string) {
  return request.mock.calls.map(([req]) => req).filter((req) => req.url === url);
}

function selects(view: VueWrapper, index = 0) {
  return view.findAllComponents(ProvinceCitySelect)[index].findAllComponents(ElSelect);
}

async function choose(field: VueWrapper, value?: string) {
  field.vm.$emit("update:modelValue", value);
  field.vm.$emit("change", value);
  await flushPromises();
}

async function click(view: VueWrapper, text: string) {
  await view
    .findAll("button")
    .find((button) => button.text() === text)!
    .trigger("click");
  await flushPromises();
}

async function submit(view: VueWrapper) {
  await view.get("form").trigger("submit");
  await flushPromises();
}

describe("旅游后台省市联动", () => {
  it("知识库：先省后市、单省筛选、清空和重置", async () => {
    perms.add("travel:knowledge-base:list");
    const view = mount(KnowledgeBase, { global });
    await flushPromises();
    const [province, city] = selects(view);
    expect(city.props("disabled")).toBe(true);
    expect(calls(districts).map((req) => req.params)).toEqual([{ parentId: 0, level: 1 }]);
    expect(calls(knowledge)[0].params).toMatchObject({ curPage: 1, pageSize: 10 });
    expect(view.text()).toContain("湖南省 / 长沙市");

    await choose(province, "430000");
    expect(calls(districts).at(-1).params).toEqual({ parentId: 430000, level: 2 });
    expect(city.props("disabled")).toBe(false);
    expect(city.findAllComponents(ElOption).map((o) => o.props("value"))).toEqual(["430100"]);
    await submit(view);
    expect(calls(knowledge).at(-1).params.provinceId).toBe("430000");
    expect(calls(knowledge).at(-1).params.districtId).toBeFalsy();

    await choose(city, "430100");
    await submit(view);
    expect(calls(knowledge).at(-1).params).toMatchObject({
      provinceId: "430000",
      districtId: "430100",
    });
    await choose(province, "420000");
    expect(city.props("modelValue")).toBeFalsy();
    expect(city.findAllComponents(ElOption).map((o) => o.props("value"))).toEqual(["420100"]);
    await submit(view);
    expect(calls(knowledge).at(-1).params.provinceId).toBe("420000");
    expect(calls(knowledge).at(-1).params.districtId).toBeFalsy();
    await click(view, "重置");
    expect(province.props("modelValue")).toBeFalsy();
    expect(city.props("disabled")).toBe(true);
    expect(calls(knowledge).at(-1).params.provinceId).toBeFalsy();
    expect(calls(knowledge).at(-1).params.districtId).toBeFalsy();
    expect(calls(districts).every((req) => req.params.parentId != null)).toBe(true);
  });

  it("知识库：编辑回显原省市，与筛选条件隔离", async () => {
    perms.add("travel:knowledge-base:list");
    perms.add("travel:knowledge-base:update");
    const view = mount(KnowledgeBase, { global });
    await flushPromises();
    await click(view, "编辑");
    const [province, city] = selects(view, 1);
    expect(province.props("modelValue")).toBe("430000");
    expect(city.props("modelValue")).toBe("430100");
    expect(city.text()).toContain("长沙市");
    await choose(province);
    expect(city.props("modelValue")).toBeFalsy();
    expect(city.props("disabled")).toBe(true);
    expect(selects(view)[0].props("modelValue")).toBeFalsy();
  });

  it("新增知识库只提交市级区划代码和名称，较慢的旧请求不会覆盖新省份", async () => {
    perms.add("travel:knowledge-base:list");
    perms.add("travel:knowledge-base:create");
    const view = mount(KnowledgeBase, { global });
    await flushPromises();
    await click(view, "新增知识库");
    const [province, city] = selects(view, 1);
    expect(city.props("disabled")).toBe(true);
    let resolveOld!: (data: (typeof changsha)[]) => void;
    request.mockImplementationOnce(() => new Promise((resolve) => (resolveOld = resolve)));
    await choose(province, "430000");
    await choose(province, "420000");
    resolveOld([changsha]);
    await flushPromises();
    expect(city.findAllComponents(ElOption).map((o) => o.props("value"))).toEqual(["420100"]);
    await choose(city, "420100");
    const type = view
      .findAllComponents(ElSelect)
      .find((s) => s.props("placeholder") === "请选择旅游需求类型")!;
    expect(type.findAllComponents(ElOption).map((item) => item.props("value"))).toEqual([
      "景点攻略",
      "美食攻略",
      "住宿攻略",
      "交通攻略",
      "行程攻略",
      "出行注意事项",
    ]);
    expect(calls(knowledge).at(-1).params.districtId).toBe("420100");
    await choose(type, "交通攻略");
    await click(view, "确定");
    expect(calls(knowledge).find((req) => req.method === "post")?.data).toEqual({
      districtId: "420100",
      name: "交通攻略",
    });
  });

  it("同城已建的类型包含停用项，换城时重置并只显示当前市的占用情况", async () => {
    perms.add("travel:knowledge-base:list").add("travel:knowledge-base:create");
    const view = mount(KnowledgeBase, { global });
    await flushPromises();
    await click(view, "新增知识库");
    const [province, city] = selects(view, 1);
    await choose(province, "430000");
    request.mockResolvedValueOnce(page({ ...row, status: 1 }));
    await choose(city, "430100");
    const type = view
      .findAllComponents(ElSelect)
      .find((s) => s.props("placeholder") === "请选择旅游需求类型")!;
    const first = () => type.findAllComponents(ElOption)[0];
    expect(first().props("disabled")).toBe(true);
    expect(first().props("label")).toContain("已建");
    await choose(type, "交通攻略");
    await choose(province, "420000");
    await choose(city, "420100");
    expect(type.props("modelValue")).toBeFalsy();
    expect(first().props("disabled")).toBe(false);
  });

  it("攻略检索按省市区划过滤，无知识库查看权限时忽略知识库参数", async () => {
    perms.add("travel:search-test:list");
    perms.add("travel:document:list");
    route.query = { mode: "DOCUMENT", knowledgeBaseId: "23" };
    const view = mount(SearchPage, { global });
    await flushPromises();
    expect(calls(knowledge)).toHaveLength(0);
    const [province, city] = selects(view);
    await choose(province, "430000");
    expect(city.findAllComponents(ElOption).map((o) => o.props("value"))).toEqual(["430100"]);
    await choose(city, "430100");
    await view.get('input[placeholder^="输入游客问题"]').setValue("长沙");
    await submit(view);
    expect(calls(search + "/query").at(-1)?.data).toEqual({
      mode: "DOCUMENT",
      question: "长沙",
      topK: 5,
      provinceId: "430000",
      districtId: "430100",
    });
    await click(view, "重置");
    expect(city.props("disabled")).toBe(true);
    expect(city.props("modelValue")).toBeFalsy();
  });

  it("检索筛选省市改变时清空已选知识库", async () => {
    perms.add("travel:search-test:list");
    perms.add("travel:document:list");
    perms.add("travel:knowledge-base:list");
    route.query = {
      mode: "DOCUMENT",
      provinceId: "430000",
      districtId: "430100",
      knowledgeBaseId: "23",
    };
    const view = mount(SearchPage, { global });
    await flushPromises();
    const [province, city] = selects(view);
    expect(city.text()).toContain("长沙市");
    await view.get('input[placeholder^="输入游客问题"]').setValue("长沙");
    await submit(view);
    expect(calls(search + "/query").at(-1)?.data.knowledgeBaseId).toBe("23");
    await choose(province, "420000");
    await submit(view);
    expect(calls(search + "/query").at(-1)?.data).toEqual({
      mode: "DOCUMENT",
      question: "长沙",
      topK: 5,
      provinceId: "420000",
    });
  });

  it("没有知识库查看权时不加载省市和知识库", async () => {
    const view = mount(KnowledgeBase, { global });
    await flushPromises();
    expect(view.findComponent(ProvinceCitySelect).exists()).toBe(false);
    expect(request).not.toHaveBeenCalled();
  });
});
