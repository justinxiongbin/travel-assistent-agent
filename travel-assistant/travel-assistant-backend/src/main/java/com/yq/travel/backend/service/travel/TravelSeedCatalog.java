package com.yq.travel.backend.service.travel;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yq.travel.backend.service.travel.TravelDataImporter.Summary;
import com.yq.travel.entity.dto.travel.*;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.framework.exception.BusinessException;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/** 仅按内置资源逐条匹配、补缺。写入策略由管理端或独立数据库初始化命令显式传入。 */
public record TravelSeedCatalog(
        JdbcTemplate db,
        Function<TravelKnowledgeBaseDTO, Response<Long>> knowledgeBases,
        Function<TravelFaqDTO, Response<Long>> faqs,
        Function<TravelSensitiveWordDTO, Response<Long>> words,
        DocumentUpload documents) {
    @FunctionalInterface
    public interface DocumentUpload {
        Response<Long> upload(Long library, String source, MultipartFile file);
    }

    public Summary apply() {
        var json = new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        Batch batch = new Batch();
        try {
            JsonNode base = json.readTree(read("travel.json"));
            JsonNode city = json.readTree(read("changsha.json"));
            checkGuideLocations(city);
            Map<String, Long> libraries = new HashMap<>();
            for (var row : city.required("knowledgeBases")) {
                var form = json.treeToValue(row, TravelKnowledgeBaseDTO.class);
                libraries.put(form.getName(), batch.ensure(
                        "select id from travel_knowledge_base where is_delete=0 and district_id=? and name=?",
                        () -> knowledgeBases.apply(form), form.getDistrictId(), form.getName()));
            }
            for (var row : city.required("faqs")) {
                var data = json.treeToValue(row, TravelFaqDTO.class);
                var form = new TravelFaqDTO(data.category(), data.question(),
                        data.answer() + "\n来源：" + row.required("source").asText(), data.variants());
                batch.ensure("select id from travel_faq where is_delete=0 and question=?",
                        () -> faqs.apply(form), form.question());
            }
            for (var row : base.required("sensitiveWords")) {
                var form = json.treeToValue(row, TravelSensitiveWordDTO.class);
                batch.ensure("select id from travel_sensitive_word where word_key=lower(trim(?))",
                        () -> words.apply(form), form.getWord());
            }
            for (var row : city.required("documents")) {
                Long library = libraries.get(row.required("knowledgeBase").asText());
                String path = row.required("file").asText();
                var file = new GuideFile(path.substring("guides/".length()), read(path));
                batch.ensure("select id from travel_document where is_delete=0 and knowledge_base_id=? and file_name=?",
                        () -> documents.upload(library, row.required("source").asText(), file), library, file.filename());
            }
            return new Summary(batch.inserted, batch.skipped, "按主记录统计，不含相似问法和异步片段。请在常见问答与知识库管理查看索引进度。");
        } catch (IOException | IllegalArgumentException e) {
            throw new BusinessException("内置资料包读取失败，请核对打包资源后重新导入，已保存的记录不会被覆盖");
        }
    }

    /** 归类调整不能变成再次上传。只允许补缺的管理员也不能借导入移动其他库的资料。 */
    private void checkGuideLocations(JsonNode city) {
        var districts = new HashMap<String, Long>();
        for (var library : city.required("knowledgeBases")) {
            districts.put(library.required("name").asText(), library.required("districtId").asLong());
        }
        for (var row : city.required("documents")) {
            String name = row.required("knowledgeBase").asText();
            String path = row.required("file").asText();
            if (!districts.containsKey(name) || !path.matches("guides/[^/\\\\]+\\.md")) {
                throw new BusinessException("请核对攻略文件名及对应知识库");
            }
            String file = path.substring("guides/".length());
            var locations = db.queryForList("""
                    select k.name from travel_document d join travel_knowledge_base k on k.id=d.knowledge_base_id
                    where d.is_delete=0 and k.is_delete=0 and k.district_id=? and d.file_name=?
                    """, String.class, districts.get(name), file);
            if (!locations.isEmpty() && !locations.contains(name)) {
                throw new BusinessException("同城其他知识库已有《" + file + "》，本次未写入。请先核对归属；旧版开发样例请按《导入开发库》重新归类。");
            }
        }
    }

    private static byte[] read(String path) throws IOException {
        try (var input = new ClassPathResource("travel-data/" + path).getInputStream()) {
            return input.readAllBytes();
        }
    }

    private class Batch {
        int inserted;
        int skipped;

        long ensure(String query, Supplier<Response<Long>> create, Object... args) {
            List<Long> matches = db.queryForList(query, Long.class, args);
            if (matches.size() > 1) throw new BusinessException("检测到多条同名资料，请先核对：" + args[args.length - 1]);
            if (!matches.isEmpty()) {
                skipped++;
                return matches.get(0);
            }
            var result = create.get();
            if (!result.getIsSuccess() || result.getData() == null) throw new BusinessException("新增资料失败，请核对后重试");
            inserted++;
            return result.getData();
        }
    }

    private record GuideFile(String filename, byte[] bytes) implements MultipartFile {
        public String getName() { return "file"; }
        public String getOriginalFilename() { return filename; }
        public String getContentType() { return "text/markdown"; }
        public boolean isEmpty() { return bytes.length == 0; }
        public long getSize() { return bytes.length; }
        public byte[] getBytes() { return bytes.clone(); }
        public InputStream getInputStream() { return new ByteArrayInputStream(bytes); }
        public void transferTo(File dest) throws IOException { Files.write(dest.toPath(), bytes); }
    }
}
