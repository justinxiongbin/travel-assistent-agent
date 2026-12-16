package com.yq.travel.backend.service.travel.impl;

import com.yq.travel.backend.config.property.QdrantProperties;
import com.yq.travel.backend.service.travel.TravelSeedCatalog;
import com.yq.travel.backend.service.travel.vector.TravelSearch;
import com.yq.travel.backend.service.travel.vector.TravelSeedRegroup;
import com.yq.travel.backend.service.travel.vector.TravelVectors;
import com.yq.travel.backend.service.travel.vector.TravelVectors.Kind;
import com.yq.travel.dao.travel.*;
import com.yq.travel.entity.domain.travel.*;
import com.yq.travel.entity.dto.travel.TravelFaqDTO;
import com.yq.travel.framework.arch.contract.BaseDO;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.framework.storage.StorageHttp;
import io.minio.BucketExistsArgs;
import io.minio.MinioClient;
import org.apache.ibatis.session.Configuration;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.beans.BeanUtils;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import javax.sql.DataSource;
import java.net.InetAddress;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;

/**
 * 仅在开发库手动执行，不进入生产 JAR、Spring 扫描或测试生命周期。
 * 复用管理端资料匹配、MyBatis、文档存储与向量任务；不登录后台或设置安全上下文。
 */
public final class TravelSeedCommand {
    // 专用迁移标记，不是管理员，无登录和菜单权限。发现与真实用户冲突时停止。
    private static final long SEED = 9007199254740991L;
    private static final String LOCK = "travel_assistant.seed.v1";
    private static final List<String> TABLES = List.of("knowledge_base",
            "faq", "faq_variant", "sensitive_word", "document", "document_chunk");
    private final JdbcTemplate db;
    private final SqlSessionTemplate sql;
    private final TravelCatalogGuard guard;
    private final TravelDocumentStorage storage;
    private final TravelVectors vectors;
    private final TransactionTemplate tx;
    private final TravelIndexWorker worker;

    public static void main(String[] args) {
        if (args.length != 1 || !List.of("--check", "--apply-dev", "--retry-dev", "--regroup-dev", "--verify").contains(args[0])) {
            throw new IllegalArgumentException("Use --check, --apply-dev, --retry-dev, --regroup-dev or --verify");
        }
        try {
            execute(args[0]);
        } catch (Exception e) {
            // 连接、SQL、供应商异常可能带用户、密钥或内网地址，不输出原异常正文。
            System.err.println("SEED FAILED: " + e.getClass().getSimpleName()
                    + (e instanceof GuardFailure ? ": " + e.getMessage() : ""));
            for (Throwable cause = e; cause != null; cause = cause.getCause()) {
                System.err.println("  " + cause.getClass().getSimpleName());
                for (var frame : cause.getStackTrace()) {
                    if (frame.getClassName().startsWith("com.yq.travel.")) {
                        System.err.println("  " + frame.getFileName() + ":" + frame.getLineNumber());
                        break;
                    }
                }
            }
            System.exit(1);
        }
    }

    private static final class GuardFailure extends IllegalStateException {
        GuardFailure(String message) { super(message); }
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new GuardFailure(message);
    }

    private static String env(String key) {
        String value = System.getenv("TRAVEL_ASSISTANT_" + key);
        require(value != null && !value.isBlank(), "Missing TRAVEL_ASSISTANT_" + key);
        return value;
    }

    private static URI internal(String url) throws Exception {
        URI uri = URI.create(url);
        require(uri.getHost() != null && uri.getUserInfo() == null, "Invalid service URI");
        for (var ip : InetAddress.getAllByName(uri.getHost())) {
            require(ip.isLoopbackAddress() || ip.isSiteLocalAddress(), "Only isolated development services allowed");
        }
        return uri;
    }

    private static void execute(String mode) throws Exception {
        String url = env("DB_URL");
        require(url.startsWith("jdbc:mysql://") && "/travel_assistant".equals(internal(url.substring(5)).getPath()),
                "Expected private MySQL development database travel_assistant");
        var connections = new DriverManagerDataSource(url, env("DB_USERNAME"), env("DB_PASSWORD"));
        try (var source = new SingleConnectionDataSource(connections.getConnection(), true)) {
            execute(mode, connections, source);
        }
    }

    private static void execute(String mode, DataSource connections, DataSource source) throws Exception {
        JdbcTemplate db = new JdbcTemplate(source);
        require("travel_assistant".equals(db.queryForObject("select database()", String.class)), "Wrong schema");
        require(db.queryForObject("select count(*) from sys_user where id=?", Long.class, SEED) == 0,
                "Reserved migration actor already in use");
        System.out.printf("Database=travel_assistant migration=%d mode=%s%n", SEED, mode);
        require("true".equalsIgnoreCase(env("MINIO_ENABLED")), "MinIO disabled");
        String endpoint = internal(env("MINIO_ENDPOINT")).toString();
        try (var minio = MinioClient.builder().endpoint(endpoint)
                .httpClient(StorageHttp.builder().build(), true)
                .credentials(env("MINIO_ACCESS_KEY"), env("MINIO_SECRET_KEY")).build();
             var context = new AnnotationConfigApplicationContext()) {
            boolean bucket = minio.bucketExists(BucketExistsArgs.builder().bucket("travel-documents").build());
            System.out.println("travel-documents bucket exists=" + bucket);
            context.registerBean(JdbcTemplate.class, () -> db);
            QdrantProperties qdrant = qdrant();
            context.registerBean(QdrantProperties.class, () -> qdrant);
            context.registerBean(OpenAiEmbeddingModel.class, TravelSeedCommand::embedding);
            context.scan(TravelVectors.class.getPackageName());
            context.refresh();
            var vectors = context.getBean(TravelVectors.class);
            require(vectors.enabled() && vectors.inspect(false).ready(), "Verify Embedding and both Qdrant collections");
            System.out.println("Qdrant collections ready; no initialization or rebuild requested");
            var command = new TravelSeedCommand(source, db, minio, vectors);
            command.counts();
            if ("--check".equals(mode)) return;
            boolean regroup = "--regroup-dev".equals(mode);
            if ("--apply-dev".equals(mode) || "--retry-dev".equals(mode) || regroup) {
                // 命名锁由专用连接持有；每条记录仍独立提交，连接关闭时自动释放。
                try (var connection = connections.getConnection();
                     var lock = connection.prepareStatement("select get_lock(?,0)")) {
                    lock.setString(1, LOCK);
                    try (var rs = lock.executeQuery()) {
                        require(rs.next() && rs.getInt(1) == 1, "A seed job is already running");
                    }
                    if (regroup) {
                        command.verify();
                        TravelSeedRegroup.run(db, command.tx, qdrant, SEED, command.storage::read);
                        return;
                    }
                    // 在插入任务之前验证模型和实际大小的请求，避免小型状态接口成功而向量请求超时。
                    context.getBean(TravelSearch.class).query(new TravelSearch.Query(
                            "FAQ", "长沙景点", 1, null, null, null, null));
                    command.apply("--retry-dev".equals(mode));
                    command.counts();
                }
            }
            command.verify();
            if ("--verify".equals(mode)) command.search(context.getBean(TravelSearch.class));
        }
    }

    private static QdrantProperties qdrant() throws Exception {
        var props = new QdrantProperties();
        props.setEnabled(Boolean.parseBoolean(env("QDRANT_ENABLED")));
        props.setUrl(internal(env("QDRANT_URL")));
        props.setApiKey(System.getenv("TRAVEL_ASSISTANT_QDRANT_API_KEY"));
        props.setFaqCollection(env("QDRANT_FAQ_COLLECTION"));
        props.setDocumentCollection(env("QDRANT_DOCUMENT_COLLECTION"));
        require("travel_faq".equals(props.getFaqCollection())
                && "travel_document_chunk".equals(props.getDocumentCollection()), "Unexpected Qdrant collections");
        props.setVectorSize(Integer.parseInt(env("QDRANT_VECTOR_SIZE")));
        props.setDistance(QdrantProperties.Distance.valueOf(env("QDRANT_DISTANCE").toUpperCase(java.util.Locale.ROOT)));
        return props;
    }

    private static OpenAiEmbeddingModel embedding() {
        String url = env("AI_EMBEDDING_BASE_URL");
        require("openai".equals(env("AI_EMBEDDING_PROVIDER")) && url.startsWith("https://"),
                "Expected configured HTTPS Embedding provider");
        var options = OpenAiEmbeddingOptions.builder().baseUrl(url).apiKey(env("AI_EMBEDDING_API_KEY"))
                .model(env("AI_EMBEDDING_MODEL")).encodingFormat(OpenAiEmbeddingOptions.EncodingFormat.FLOAT)
                .maxRetries(0).timeout(Duration.ofSeconds(45));
        String dim = System.getenv("TRAVEL_ASSISTANT_AI_EMBEDDING_DIMENSIONS");
        if (dim != null && !dim.isBlank()) options.dimensions(Integer.valueOf(dim));
        return new OpenAiEmbeddingModel(options.build());
    }

    private TravelSeedCommand(DataSource source, JdbcTemplate db, MinioClient minio, TravelVectors vectors) throws Exception {
        this.db = db;
        this.guard = new TravelCatalogGuard(db);
        this.storage = new TravelDocumentStorage(Optional.of(minio));
        this.vectors = vectors;
        var config = new Configuration();
        config.setMapUnderscoreToCamelCase(true);
        var factory = new SqlSessionFactoryBean();
        factory.setConfiguration(config);
        factory.setDataSource(source);
        factory.setTypeAliasesPackage("com.yq.travel.entity.domain.travel,com.yq.travel.entity.query.travel");
        factory.setMapperLocations(new PathMatchingResourcePatternResolver()
                .getResources("classpath*:mybatis/mapper/travel/*-mapper.xml"));
        this.sql = new SqlSessionTemplate(factory.getObject());
        this.tx = new TransactionTemplate(new DataSourceTransactionManager(source));
        this.worker = new TravelIndexWorker(sql.getMapper(TravelIndexDAO.class),
                sql.getMapper(TravelFaqDAO.class), sql.getMapper(TravelDocumentDAO.class), storage, vectors, tx);
    }

    private void counts() {
        for (String table : TABLES) {
            long n = db.queryForObject("select count(*) from travel_" + table, Long.class);
            System.out.printf("travel_%s=%d%n", table, n);
        }
    }

    private void apply(boolean retry) {
        // 该命令只用于空资料库初始化或无运营变更的重复执行，避免恢复已删数据。
        TravelSeedRegroup.checkRetiredLibraries(db);
        for (String table : TABLES) {
            String changed = ("faq_variant".equals(table) || "document_chunk".equals(table))
                    ? "" : " or is_delete<>0 or status<>0";
            if ("knowledge_base".equals(table)) changed = " or status<>0"; // 归类退役的 9 个旧目录在上面单独校验
            require(db.queryForObject("select count(*) from travel_" + table
                    + " where create_by<>? or update_by<>?" + changed, Long.class, SEED, SEED) == 0,
                    "Existing managed data in " + table + "; use the authorized Web import");
        }
        if (!retry) seed();
        for (Kind kind : Kind.values()) index(kind, retry);
    }

    private void seed() {
        var result = new TravelSeedCatalog(db,
                form -> tx.execute(s -> {
                    var item = new TravelKnowledgeBaseDO();
                    BeanUtils.copyProperties(form, item);
                    guard.library(null, item);
                    return save(item, sql.getMapper(TravelKnowledgeBaseDAO.class)::insert);
                }),
                form -> tx.execute(s -> faq(form)),
                form -> tx.execute(s -> {
                    var item = new TravelSensitiveWordDO();
                    BeanUtils.copyProperties(form, item);
                    return save(item, sql.getMapper(TravelSensitiveWordDAO.class)::insert);
                }),
                (library, source, file) -> tx.execute(s -> document(library, source, file))
        ).apply();
        System.out.printf("Catalog inserted=%d skipped=%d%n", result.inserted(), result.skipped());
    }

    private void index(Kind kind, boolean retry) {
        boolean faq = kind == Kind.FAQ;
        String table = faq ? "travel_faq" : "travel_document";
        int ready = faq ? 2 : 4;
        // 管理后台也会认领待处理记录；正常导入要连同已被后台认领的首批记录一起等到就绪。
        String criteria = " where create_by=? and update_by=? and index_revision=1 and is_delete=0 and status=0"
                + (retry ? " and index_state=?" : " and index_state>=0 and index_state<?");
        int state = retry ? ready + 1 : ready;
        var ids = db.queryForList("select id from " + table + criteria + " order by id",
                Long.class, SEED, SEED, state);
        for (long id : ids) {
            if (retry) {
                require(vectors.count(kind, id, 1) == 0, "Unexpected existing points for " + table + " #" + id);
                require(vectors.count(kind, id, 2) == 0, "Unexpected new points for " + table + " #" + id);
                tx.executeWithoutResult(s -> {
                    require(!db.queryForList("select id from " + table + criteria + " and id=? for update",
                            Long.class, SEED, SEED, state, id).isEmpty(), "Concurrent change");
                    int n = faq ? sql.getMapper(TravelFaqDAO.class).reindex(id, SEED)
                            : sql.getMapper(TravelDocumentDAO.class).reindex(id, SEED);
                    require(n == 1, "Requeue failed");
                });
            }
            int revision = retry ? 2 : 1;
            if (vectors.count(kind, id, revision) == 0) {
                // 与后台共用原子 claim；另一方先认领就不会再次调用模型。
                worker.consumePending(kind, new TravelIndexJobDO(id, revision, SEED));
            }
            awaitReady(db, kind, id, revision);
            System.out.printf("Indexed %s #%d%n", table, id);
        }
    }

    static void awaitReady(JdbcTemplate db, Kind kind, long id, int revision) {
        String table = kind == Kind.FAQ ? "travel_faq" : "travel_document";
        int ready = kind == Kind.FAQ ? 2 : 4;
        long until = System.nanoTime() + Duration.ofMinutes(3).toNanos();
        for (;;) {
            int state = db.queryForObject("select index_state from " + table
                            + " where id=? and index_revision=? and create_by=? and update_by=? and is_delete=0 and status=0",
                    Integer.class, id, revision, SEED, SEED);
            if (state == ready) return;
            // 只等待同一批次处理中。待处理但已有残留向量、明确失败、换批或被人工修改均应停止。
            require(state > 0 && state < ready && System.nanoTime() < until, "Check index state of " + table + " #" + id);
            try {
                Thread.sleep(1000);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new GuardFailure("Interrupted waiting for " + table + " #" + id);
            }
        }
    }

    private static <T extends BaseDO> Response<Long> save(T row, ToIntFunction<T> insert) {
        row.setId(null);
        row.setCreateBy(SEED);
        row.setUpdateBy(SEED);
        require(insert.applyAsInt(row) == 1 && row.getId() != null, "Insert failed");
        return Response.writeSuccess(row.getId());
    }

    private Response<Long> faq(TravelFaqDTO form) {
        TravelFaqDAO faqs = sql.getMapper(TravelFaqDAO.class);
        var item = new TravelFaqDO();
        item.setQuestion(form.question().strip());
        item.setCategory(form.category().strip());
        item.setAnswer(form.answer().strip());
        var result = save(item, faqs::insert);
        var variants = form.variants().stream().map(String::strip)
                .filter(q -> !q.equals(item.getQuestion())).distinct().toList();
        if (!variants.isEmpty()) {
            require(faqs.insertVariants(item.getId(), variants, SEED) == variants.size(), "Variant insert failed");
        }
        return result;
    }

    private Response<Long> document(long library, String source, MultipartFile file) {
        var docs = sql.getMapper(TravelDocumentDAO.class);
        var item = storage.upload(file);
        require(docs.lockActiveKnowledgeBase(library) != null, "Knowledge base disabled");
        item.setSource(source.strip());
        item.setKnowledgeBaseId(library);
        return save(item, docs::insert);
    }

    private void verify() {
        for (Kind kind : Kind.values()) {
            boolean faq = kind == Kind.FAQ;
            String table = faq ? "travel_faq" : "travel_document";
            var ids = db.queryForList("select id from " + table
                    + " where create_by=? and update_by=? and is_delete=0 and status=0 order by id", Long.class, SEED, SEED);
            require(!ids.isEmpty(), "No seed records in " + table);
            long total = 0;
            for (long id : ids) {
                int revision = db.queryForObject("select index_revision from " + table + " where id=?", Integer.class, id);
                require(db.queryForObject("select count(*) from " + table
                                + " where id=? and index_state=? and index_revision=?", Long.class, id, faq ? 2 : 4, revision) == 1,
                        "Unexpected index state: " + table + " #" + id);
                long expected = faq ? 1 + sql.getMapper(TravelFaqDAO.class).queryVariants(List.of(id)).size()
                        : sql.getMapper(TravelDocumentDAO.class).countChunks(id);
                require(expected > 0 && vectors.count(kind, id, revision) == expected,
                        "Vector count mismatch: " + table + " #" + id);
                if (!faq) {
                    var doc = sql.getMapper(TravelDocumentDAO.class).queryById(id);
                    require(storage.read(doc.getObjectKey()).length > 0, "MinIO object unreadable");
                }
                total += expected;
            }
            System.out.printf("Verified %s records=%d vectors=%d%n", table, ids.size(), total);
        }
    }

    private void search(TravelSearch search) {
        String question = db.queryForObject(
                "select question from travel_faq where create_by=? and update_by=? order by id limit 1", String.class, SEED, SEED);
        for (Kind kind : Kind.values()) {
            var result = search.query(new TravelSearch.Query(kind.name(), question, 3,
                    null, null, null, null));
            require(!result.hits().isEmpty() && (kind != Kind.FAQ || result.matched()), "No hits in " + kind);
            System.out.printf("Search %s hits=%d%n", kind, result.hits().size());
        }
    }
}
