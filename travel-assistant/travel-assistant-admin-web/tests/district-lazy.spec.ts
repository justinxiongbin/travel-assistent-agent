import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { enableAutoUnmount, flushPromises, mount } from "@vue/test-utils";
import ElementPlus, { ElSelect, ElTable } from "element-plus";
import District from "@/views/system/district/index.vue";
import ProvinceCitySelect from "@/components/ProvinceCitySelect/index.vue";

const api = vi.hoisted(() => ({
  getList: vi.fn(),
  getPage: vi.fn(),
  getFormData: vi.fn(),
  create: vi.fn(),
  update: vi.fn(),
}));
vi.mock("@/api/system/district", () => ({ default: api }));

const province = { id: 430000, name: "湖南省", parentId: 0, level: 1 };
const city = { id: 430100, name: "长沙市", parentId: province.id, level: 2 };
const county = { id: 430104, name: "岳麓区", parentId: city.id, level: 3 };
const districts = [province, city, county];

enableAutoUnmount(afterEach);
beforeEach(() => {
  vi.resetAllMocks();
  api.getList.mockImplementation(async ({ parentId }) => {
    if (parentId === undefined) throw new Error("Unexpected unscoped request");
    return districts.filter((item) => item.parentId === Number(parentId));
  });
  api.getFormData.mockImplementation(async (id) =>
    districts.find((item) => item.id === Number(id))
  );
  api.getPage.mockResolvedValue({ data: [county], page: { total: 1 } });
  api.create.mockResolvedValue(undefined);
});

async function page() {
  const wrapper = mount(District, {
    global: {
      plugins: [ElementPlus],
      stubs: {
        ElDialog: {
          props: ["modelValue"],
          template: '<div v-if="modelValue" class="el-dialog"><slot /><slot name="footer" /></div>',
        },
      },
      directives: { hasPerm: () => {} },
    },
  });
  await flushPromises();
  return wrapper;
}

describe("省市区管理按上级加载", () => {
  it("初始只有省份，选择省份才取城市，选市查询区县，重置恢复省份", async () => {
    const wrapper = await page();
    expect(api.getList).toHaveBeenCalledTimes(1);
    expect(api.getList).toHaveBeenCalledWith({ parentId: 0, level: 1 });
    const [provinces, cities] = wrapper
      .getComponent(ProvinceCitySelect)
      .findAllComponents(ElSelect);
    expect(cities.props("disabled")).toBe(true);
    provinces.vm.$emit("update:modelValue", String(province.id));
    provinces.vm.$emit("change", String(province.id));
    await flushPromises();
    expect(api.getList).toHaveBeenLastCalledWith({ parentId: province.id, level: 2 });
    expect(cities.props("disabled")).toBe(false);
    cities.vm.$emit("update:modelValue", String(city.id));
    cities.vm.$emit("change", String(city.id));
    await wrapper.get("form").trigger("submit");
    await flushPromises();
    expect(api.getList).toHaveBeenLastCalledWith({ parentId: city.id });
    expect(wrapper.getComponent(ElTable).props("data")).toMatchObject([county]);
    await wrapper
      .findAll("button")
      .find((item) => item.text() === "重置")!
      .trigger("click");
    await flushPromises();
    expect(wrapper.getComponent(ElTable).props("data")).toMatchObject([province]);
    expect(cities.props("disabled")).toBe(true);
    expect(api.getPage).not.toHaveBeenCalled();
  });

  it("展开树只查当前父级，不在打开行内新增时再下载区划树", async () => {
    const wrapper = await page();
    const resolve = vi.fn();
    await wrapper.getComponent(ElTable).props("load")!(province, {}, resolve);
    expect(api.getList).toHaveBeenLastCalledWith({ parentId: province.id });
    expect(resolve).toHaveBeenCalledWith([expect.objectContaining({ ...city, hasChildren: true })]);
    await wrapper
      .get("tbody")
      .findAll("button")
      .find((item) => item.text() === "新增")!
      .trigger("click");
    await flushPromises();
    expect(api.getList).toHaveBeenCalledTimes(2);
    expect(api.getFormData).not.toHaveBeenCalled();
    expect(wrapper.get(".el-dialog input").element).toHaveProperty("value", province.name);
    await wrapper.get('input[placeholder="请输入区域名称"]').setValue(city.name);
    await wrapper.get('input[placeholder="请输入行政编码"]').setValue(String(city.id));
    await wrapper
      .findAll("button")
      .find((item) => item.text() === "确定")!
      .trigger("click");
    await flushPromises();
    expect(api.create).toHaveBeenCalledWith(expect.objectContaining(city));
    expect(api.update).not.toHaveBeenCalled();
  });

  it("按名称分页搜索，编辑只查询当前区划和缺失父级详情", async () => {
    const wrapper = await page();
    await wrapper.get('input[placeholder^="请输入关键字"]').setValue(county.name);
    await wrapper.get("form").trigger("submit");
    await flushPromises();
    expect(api.getPage).toHaveBeenCalledWith(
      expect.objectContaining({
        keywords: county.name,
        curPage: 1,
        pageSize: 10,
      })
    );
    await wrapper
      .get("tbody")
      .findAll("button")
      .find((item) => item.text() === "编辑")!
      .trigger("click");
    await flushPromises();
    expect(api.getList).toHaveBeenCalledTimes(1);
    expect(api.getFormData.mock.calls).toEqual([[String(county.id)], [String(city.id)]]);
    expect(wrapper.get(".el-dialog input").element).toHaveProperty("value", city.name);
    expect(wrapper.get('input[placeholder="请输入行政编码"]').attributes("disabled")).toBeDefined();
  });
});
