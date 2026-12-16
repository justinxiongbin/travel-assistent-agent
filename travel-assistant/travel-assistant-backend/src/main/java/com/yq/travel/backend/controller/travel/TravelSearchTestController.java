package com.yq.travel.backend.controller.travel;

import com.yq.travel.backend.service.travel.TravelDataImporter;
import com.yq.travel.backend.service.travel.vector.TravelSearch;
import com.yq.travel.backend.service.travel.vector.TravelVectors;
import com.yq.travel.framework.arch.contract.Result;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name = "旅游检索测试")
@RestController
@RequestMapping("/api/v1/admin/travel-search-test")
@RequiredArgsConstructor
public class TravelSearchTestController {
    private final TravelVectors vectors;
    private final TravelSearch search;
    private final TravelDataImporter importer;

    @GetMapping("/status")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:search-test:list')")
    public Result<TravelVectors.Status> status() {
        return Result.success(vectors.inspect(false));
    }

    @PostMapping("/initialize")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:search-test:initialize')")
    public Result<TravelVectors.Status> initialize() {
        return Result.success(vectors.inspect(true));
    }

    @PostMapping("/query")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:search-test:list') and ("
            + "(#p0.mode() == 'FAQ' and @ss.hasPerm('travel:faq:list')) or "
            + "(#p0.mode() == 'DOCUMENT' and @ss.hasPerm('travel:document:list')))")
    public Result<TravelSearch.SearchResult> query(@Valid @RequestBody TravelSearch.Query query) {
        try {
            return Result.success(search.query(query));
        } catch (IllegalStateException ex) {
            return Result.failed(ex.getMessage());
        }
    }

    @GetMapping("/index")
    @PreAuthorize("isAuthenticated() and ((#p0 == 'FAQ' and @ss.hasPerm('travel:faq:list'))"
            + " or (#p0 == 'DOCUMENT' and @ss.hasPerm('travel:document:list')))")
    public Result<TravelSearch.IndexInfo> index(@RequestParam("mode") String mode, @RequestParam("id") long id) {
        return Result.success(search.index(TravelVectors.Kind.valueOf(mode), id));
    }

    @PostMapping("/import")
    @PreAuthorize("isAuthenticated() and @ss.hasPerm('travel:search-test:list')"
            + " and @ss.hasPerm('travel:faq:list') and @ss.hasPerm('travel:faq:create')"
            + " and @ss.hasPerm('travel:knowledge-base:list') and @ss.hasPerm('travel:knowledge-base:create')"
            + " and @ss.hasPerm('travel:document:list') and @ss.hasPerm('travel:document:create')"
            + " and @ss.hasPerm('travel:sensitive-word:list') and @ss.hasPerm('travel:sensitive-word:create')")
    public Result<TravelDataImporter.Summary> importData() {
        return Result.success(importer.importData());
    }
}
