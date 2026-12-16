package com.yq.travel.backend.controller.operation;

import com.yq.travel.assembler.dovsvo.operation.AboutInfoVODOConverterAssembler;
import com.yq.travel.entity.domain.operation.AboutInfoDO;
import com.yq.travel.entity.dto.operation.AboutInfoDTO;
import com.yq.travel.entity.query.operation.AboutInfoQuery;
import com.yq.travel.entity.vo.operation.AboutInfoVO;
import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.framework.biz.enums.LogModuleEnum;
import com.yq.travel.backend.common.annotation.Log;
import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.service.operation.AboutInfoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 关于我们 Controller
 */
@Tag(name = "11.关于我们")
@RestController
@RequestMapping("/api/v1/about")
@RequiredArgsConstructor
public class AboutInfoController {

    private final AboutInfoService aboutInfoService;
    private final AboutInfoVODOConverterAssembler aboutInfoVODOConverterAssembler;

    @Operation(summary = "获取关于我们")
    @GetMapping
    public Result<AboutInfoVO> get() {
        List<AboutInfoDO> list = aboutInfoService.queryList(new AboutInfoQuery());
        if (CollectionUtils.isNotEmpty(list)) {
            return Result.success(aboutInfoVODOConverterAssembler.completeVO(list.get(0)));
        }
        return Result.success(new AboutInfoVO());
    }

    @Operation(summary = "保存关于我们")
    @PutMapping
    @PreAuthorize("@ss.hasPerm('operation:about:update')")
    @Log(value = "保存关于我们", module = LogModuleEnum.OPERATION)
    public Result<?> save(@RequestBody AboutInfoDTO dto) {
        dto.setUpdateBy(SecurityUtils.getUserId());
        List<AboutInfoDO> list = aboutInfoService.queryList(new AboutInfoQuery());
        Response<Long> response;
        if (CollectionUtils.isNotEmpty(list)) {
            dto.setId(list.get(0).getId());
            response = aboutInfoService.updateById(dto);
        } else {
            dto.setCreateBy(SecurityUtils.getUserId());
            response = aboutInfoService.insert(dto);
        }
        return Result.judge(response.getIsSuccess());
    }

}
