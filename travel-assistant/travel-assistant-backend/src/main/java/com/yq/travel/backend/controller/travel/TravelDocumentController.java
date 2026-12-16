package com.yq.travel.backend.controller.travel;

import com.yq.travel.backend.service.travel.TravelDocumentService;
import com.yq.travel.entity.dto.travel.TravelDocumentMoveDTO;
import com.yq.travel.entity.dto.travel.TravelStatusDTO;
import com.yq.travel.entity.query.travel.TravelIndexQuery;
import com.yq.travel.entity.vo.travel.TravelDocumentChunkVO;
import com.yq.travel.entity.vo.travel.TravelDocumentVO;
import com.yq.travel.framework.arch.contract.PageResult;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.framework.arch.contract.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Tag(name = "攻略文档管理")
@RestController
@RequestMapping("/api/v1/admin/travel-documents")
@RequiredArgsConstructor
public class TravelDocumentController {

    private final TravelDocumentService documentService;

    @Operation(summary = "攻略文档分页")
    @GetMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:document:list')")
    public PageResult<TravelDocumentVO> getPage(TravelIndexQuery query) {
        return PageResult.success(documentService.queryForPage(query));
    }

    @Operation(summary = "攻略文档详情")
    @GetMapping("/{id}/form")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:document:list')")
    public Result<TravelDocumentVO> getFormData(@PathVariable("id") Long id) {
        return Result.success(documentService.queryById(id));
    }

    @Operation(summary = "下载攻略原件")
    @GetMapping("/{id}/download")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:document:list')")
    public ResponseEntity<byte[]> download(@PathVariable("id") Long id) {
        var original = documentService.download(id);
        var header = ContentDisposition.attachment().filename(original.fileName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, header.toString())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(original.bytes());
    }

    @Operation(summary = "上传攻略文档并登记待处理批次")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:document:create')")
    public Result<String> create(
            @RequestParam("knowledgeBaseId") Long knowledgeBaseId,
            @RequestParam(value = "source", required = false) String source,
            @RequestParam("file") MultipartFile file) {
        Response<Long> response = documentService.upload(knowledgeBaseId, source, file);
        return Result.success(response.getData().toString());
    }

    @Operation(summary = "分页查看当前批次的原文片段")
    @GetMapping("/{id}/chunks")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:document:list')")
    public PageResult<TravelDocumentChunkVO> getChunks(@PathVariable("id") Long id, TravelIndexQuery page) {
        return PageResult.success(documentService.queryChunks(id, page));
    }

    @Operation(summary = "调整攻略归属并提交索引重建")
    @PutMapping("/{id}/knowledge-base")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:knowledge-base:list')"
            + " and @ss.hasPerm('travel:knowledge-base:update') and @ss.hasPerm('travel:document:list')"
            + " and @ss.hasPerm('travel:document:reindex')")
    public Result<Void> changeKnowledgeBase(@PathVariable("id") Long id, @Valid @RequestBody TravelDocumentMoveDTO form) {
        return Result.judge(documentService.changeKnowledgeBase(id, form).getIsSuccess());
    }

    @Operation(summary = "启停攻略文档")
    @PutMapping("/{id}/status")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:document:status')")
    public Result<Void> changeStatus(@PathVariable("id") Long id, @RequestBody TravelStatusDTO form) {
        return Result.judge(documentService.changeStatus(id, form.requireStatus()).getIsSuccess());
    }

    @Operation(summary = "提交攻略文档索引重建请求")
    @PostMapping("/{id}/reindex")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:document:reindex')")
    public Result<Void> reindex(@PathVariable("id") Long id) {
        return Result.judge(documentService.reindex(id).getIsSuccess());
    }

    @Operation(summary = "批量删除攻略文档")
    @DeleteMapping
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:document:delete')")
    public Result<Void> deleteByIds(@RequestBody List<Long> ids) {
        return Result.judge(documentService.deleteByIds(ids).getIsSuccess());
    }
}
