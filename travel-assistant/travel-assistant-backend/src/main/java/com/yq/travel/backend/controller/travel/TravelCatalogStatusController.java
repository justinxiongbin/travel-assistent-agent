package com.yq.travel.backend.controller.travel;

import com.yq.travel.backend.service.travel.TravelCatalogStatusService;
import com.yq.travel.entity.dto.travel.TravelStatusDTO;
import com.yq.travel.framework.arch.contract.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "旅游资料启停")
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class TravelCatalogStatusController {
    private final TravelCatalogStatusService service;

    @Operation(summary = "启停知识库")
    @PutMapping("/travel-knowledge-bases/{id}/status")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:knowledge-base:status')")
    public Result<Void> knowledgeBase(@PathVariable("id") long id, @RequestBody TravelStatusDTO form) {
        return Result.judge(service.knowledgeBase(id, form));
    }

    @Operation(summary = "启停敏感词")
    @PutMapping("/travel-sensitive-words/{id}/status")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:sensitive-word:status')")
    public Result<Void> sensitiveWord(@PathVariable("id") long id, @RequestBody TravelStatusDTO form) {
        return Result.judge(service.sensitiveWord(id, form));
    }
}
