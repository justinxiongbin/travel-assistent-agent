package com.yq.travel.backend.controller.system;

import com.yq.travel.assembler.dovsvo.system.LogVODOConverterAssembler;
import com.yq.travel.assembler.dtovsquery.system.LogDTOQueryConverterAssembler;
import com.yq.travel.framework.arch.contract.BaseQuery;
import com.yq.travel.framework.arch.contract.PageResult;
import com.yq.travel.entity.domain.system.LogDO;
import com.yq.travel.entity.dto.system.LogDTO;
import com.yq.travel.entity.query.system.LogQuery;
import com.yq.travel.entity.vo.system.LogVO;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.service.system.LogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 日志控制层
 *
 * @author Ray.Hao
 * @since 2.10.0
 */
@Tag(name = "10.日志接口")
@RestController
@RequestMapping("/api/v1/logs")
@RequiredArgsConstructor
public class LogController {

    private final LogService logService;

    private final LogDTOQueryConverterAssembler logDTOQueryConverterAssembler;

    private final LogVODOConverterAssembler logVODOConverterAssembler;

    @Operation(summary = "日志分页列表")
    @GetMapping
    public PageResult<LogVO> getLogPage(LogDTO logDTO) {
        LogQuery logQuery = logDTOQueryConverterAssembler.completeQuery(logDTO);
        logQuery.orderBy("create_at", BaseQuery.OrderType.Desc);
        PagedResponse<LogDO> pagedResponse = logService.queryForPage(logQuery);
        return PageResult.success(logVODOConverterAssembler.completeVOList(pagedResponse.getData()), pagedResponse.getPage());
    }

}
