package com.yq.travel.backend.controller.system;

import com.yq.travel.assembler.dovsvo.system.DictItemVODOConverterAssembler;
import com.yq.travel.assembler.dovsvo.system.DictVODOConverterAssembler;
import com.yq.travel.assembler.dtovsquery.system.DictDTOQueryConverterAssembler;
import com.yq.travel.assembler.dtovsquery.system.DictItemDTOQueryConverterAssembler;
import com.yq.travel.backend.common.annotation.Log;
import com.yq.travel.backend.common.annotation.RepeatSubmit;
import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.backend.service.websocket.WebSocketService;
import com.yq.travel.entity.domain.system.DictItemDO;
import com.yq.travel.entity.dto.system.DictItemDTO;
import com.yq.travel.entity.query.system.DictItemQuery;
import com.yq.travel.entity.vo.system.DictItemOptionVO;
import com.yq.travel.entity.vo.system.DictItemVO;
import com.yq.travel.framework.arch.contract.BaseQuery;
import com.yq.travel.framework.exception.BusinessException;
import com.yq.travel.framework.arch.contract.PageResult;
import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.entity.domain.system.DictDO;
import com.yq.travel.entity.dto.system.DictDTO;
import com.yq.travel.entity.query.system.DictQuery;
import com.yq.travel.entity.vo.system.DictVO;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.biz.enums.LogModuleEnum;
import com.yq.travel.framework.biz.model.Option;
import com.yq.travel.service.system.DictItemService;
import com.yq.travel.service.system.DictService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;

/**
 * 字典控制层
 *
 * @author Ray.Hao
 * @since 2.9.0
 */
@Tag(name = "06.字典接口")
@RestController
@RequestMapping("/api/v1/dicts")
@RequiredArgsConstructor
public class DictController {

    private final DictService dictService;
    private final DictItemService dictItemService;
    private final WebSocketService webSocketService;
    private final DictDTOQueryConverterAssembler dictDTOQueryConverterAssembler;
    private final DictVODOConverterAssembler dictVODOConverterAssembler;
    private final DictItemDTOQueryConverterAssembler dictItemDTOQueryConverterAssembler;
    private final DictItemVODOConverterAssembler dictItemVODOConverterAssembler;

    //---------------------------------------------------
    // 字典相关接口
    //---------------------------------------------------
    @Operation(summary = "字典分页列表")
    @GetMapping
    @Log(value = "字典分页列表", module = LogModuleEnum.DICT)
    public PageResult<DictVO> getDictPage(DictDTO dictDTO) {
        DictQuery dictQuery = dictDTOQueryConverterAssembler.completeQuery(dictDTO);
        PagedResponse<DictDO> pagedResponse = dictService.queryForPage(dictQuery);
        return PageResult.success(dictVODOConverterAssembler.completeVOList(pagedResponse.getData()), pagedResponse.getPage());
    }


    @Operation(summary = "字典列表")
    @GetMapping("/options")
    public Result<List<Option<String>>> getDictList() {
        DictQuery dictQuery = new DictQuery();
        dictQuery.setStatus(0);
        List<DictDO> dictDOS = dictService.queryList(dictQuery);
        List<Option<String>> list = dictDOS.stream().map(item -> new Option<>(item.getDictCode(), item.getName())).toList();
        return Result.success(list);
    }

    @Operation(summary = "获取字典表单数据")
    @GetMapping("/{id}/form")
    public Result<DictVO> getDictForm(@Parameter(description = "字典ID") @PathVariable("id") Long id) {
        DictQuery dictQuery = new DictQuery();
        dictQuery.setId(id);
        List<DictDO> dictDOS = dictService.queryList(dictQuery);
        if (CollectionUtils.isEmpty(dictDOS)) {
            throw new BusinessException("字典不存在");
        }
        return Result.success(dictVODOConverterAssembler.completeVO(dictDOS.get(0)));
    }

    @Operation(summary = "新增字典")
    @PostMapping
    @PreAuthorize("@ss.hasPerm('sys:dict:create')")
    @RepeatSubmit
    public Result<?> saveDict(@Valid @RequestBody DictDTO formData) {
        boolean result = dictService.insert(formData).getIsSuccess();
        // 发送字典更新通知
        if (result) {
            webSocketService.broadcastDictChange(formData.getDictCode());
        }
        return Result.judge(result);
    }

    @Operation(summary = "修改字典")
    @PutMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('sys:dict:update')")
    public Result<?> updateDict(
            @PathVariable("id") Long id,
            @RequestBody DictDTO dictForm) {
        dictForm.setId(id);
        dictForm.setUpdateBy(SecurityUtils.getUserId());
        boolean status = dictService.updateDict(dictForm);
        // 发送字典更新通知
        if (status && dictForm.getDictCode() != null) {
            webSocketService.broadcastDictChange(dictForm.getDictCode());
        }
        return Result.judge(status);
    }

    @Operation(summary = "删除字典")
    @DeleteMapping("/{ids}")
    @PreAuthorize("@ss.hasPerm('sys:dict:delete')")
    public Result<?> deleteDictionaries(
            @Parameter(description = "字典ID，多个以英文逗号(,)拼接") @PathVariable("ids") String ids) {
        List<Long> idList = Arrays.stream(ids.split(",")).map(Long::parseLong).toList();
        // 获取字典编码列表，用于发送删除通知
        List<String> dictCodes = dictService.getDictCodesByIds(idList);

        dictService.deleteDictByIds(idList);

        // 发送字典删除通知
        for (String dictCode : dictCodes) {
            webSocketService.broadcastDictChange(dictCode);
        }

        return Result.success();
    }


    //---------------------------------------------------
    // 字典项相关接口
    //---------------------------------------------------
    @Operation(summary = "字典项分页列表")
    @GetMapping("/{dictCode}/items")
    public PageResult<DictItemVO> getDictItemPage(
            @PathVariable("dictCode") String dictCode,
            DictItemDTO dictItemDTO) {
        dictItemDTO.setDictCode(dictCode);
        DictItemQuery dictItemQuery = dictItemDTOQueryConverterAssembler.completeQuery(dictItemDTO);
        PagedResponse<DictItemDO> pagedResponse = dictItemService.queryForPage(dictItemQuery);
        return PageResult.success(dictItemVODOConverterAssembler.completeVOList(pagedResponse.getData()), pagedResponse.getPage());
    }

    @Operation(summary = "字典项列表")
    @GetMapping("/{dictCode}/items/options")
    public Result<List<DictItemOptionVO>> getDictItems(
            @Parameter(description = "字典编码") @PathVariable("dictCode") String dictCode) {
        DictItemQuery dictItemQuery = new DictItemQuery();
        dictItemQuery.setDictCode(dictCode);
        dictItemQuery.setStatus(0);
        dictItemQuery.orderBy("sort", BaseQuery.OrderType.Asc);
        List<DictItemDO> dictItemDOS = dictItemService.queryList(dictItemQuery);
        List<DictItemOptionVO> list = dictItemDOS.stream()
                .map(item -> {
                    DictItemOptionVO dictItemOptionVo = new DictItemOptionVO();
                    dictItemOptionVo.setLabel(item.getLabel());
                    dictItemOptionVo.setValue(item.getValue());
                    dictItemOptionVo.setTagType(item.getTagType());
                    return dictItemOptionVo;
                }).toList();

        return Result.success(list);
    }

    @Operation(summary = "新增字典项")
    @PostMapping("/{dictCode}/items")
    @PreAuthorize("@ss.hasPerm('sys:dict-item:create')")
    @RepeatSubmit
    public Result<Void> saveDictItem(
            @PathVariable("dictCode") String dictCode,
            @Valid @RequestBody DictItemDTO formData) {
        formData.setDictCode(dictCode);
        formData.setCreateBy(SecurityUtils.getUserId());
        boolean result = dictItemService.insert(formData).getIsSuccess();

        // 发送字典更新通知
        if (result) {
            webSocketService.broadcastDictChange(dictCode);
        }

        return Result.judge(result);
    }

    @Operation(summary = "字典项表单数据")
    @GetMapping("/{dictCode}/items/{itemId}/form")
    public Result<DictItemVO> getDictItemForm(
            @PathVariable("dictCode") String dictCode,
            @Parameter(description = "字典项ID") @PathVariable("itemId") Long itemId) {
        DictItemQuery dictItemQuery = new DictItemQuery();
        dictItemQuery.setId(itemId);
        List<DictItemDO> dictItemDOS = dictItemService.queryList(dictItemQuery);
        if (CollectionUtils.isNotEmpty(dictItemDOS)) {
            return Result.success(dictItemVODOConverterAssembler.completeVO(dictItemDOS.get(0)));
        }
        return Result.failed("为查询到相关数据");
    }

    @Operation(summary = "修改字典项")
    @PutMapping("/{dictCode}/items/{itemId}")
    @PreAuthorize("@ss.hasPerm('sys:dict-item:update')")
    @RepeatSubmit
    public Result<?> updateDictItem(
            @PathVariable("dictCode") String dictCode,
            @PathVariable("itemId") Long itemId,
            @RequestBody DictItemDTO formData
    ) {
        formData.setId(itemId);
        formData.setDictCode(dictCode);
        formData.setUpdateBy(SecurityUtils.getUserId());
        boolean status = dictItemService.updateById(formData).getIsSuccess();

        // 发送字典更新通知
        if (status) {
            webSocketService.broadcastDictChange(dictCode);
        }

        return Result.judge(status);
    }

    @Operation(summary = "删除字典项")
    @DeleteMapping("/{dictCode}/items/{itemIds}")
    @PreAuthorize("@ss.hasPerm('sys:dict-item:delete')")
    public Result<Void> deleteDictItems(
            @PathVariable("dictCode") String dictCode,
            @Parameter(description = "字典ID，多个以英文逗号(,)拼接") @PathVariable("itemIds") String itemIds) {
        List<Long> idList = Arrays.stream(itemIds.split(","))
                .map(Long::parseLong)
                .toList();
        DictItemQuery dictItemQuery = new DictItemQuery();
        dictItemQuery.setIdList(idList);
        dictItemService.deleteByCondition(dictItemQuery);

        // 发送字典更新通知
        webSocketService.broadcastDictChange(dictCode);

        return Result.success();
    }

}
