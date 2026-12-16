package com.yq.travel.datasource;

import com.alibaba.druid.pool.DruidDataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.type.JdbcType;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.annotation.MapperScan;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.SQLException;


/**
 * 多数据源（副数据原）
 */
//@Configuration
//@ConditionalOnBean({MultiDataSourcePropertiesSecond.class})
//@MapperScan(basePackages = "com.yq.travel.dao.doris", sqlSessionTemplateRef = "sqlSessionTemplateDoris")
@Deprecated
public class MultiDataSourceConfigurationSecond {

    private final static Logger logger = LoggerFactory.getLogger(MultiDataSourceConfigurationSecond.class);

    @Bean("dataSourceDoris")
    public DataSource dataSourceDoris(MultiDataSourcePropertiesSecond multiDataSourcePropertiesSecond) {
        DruidDataSource datasource = new DruidDataSource();

        datasource.setUrl(multiDataSourcePropertiesSecond.getUrl());
        datasource.setUsername(multiDataSourcePropertiesSecond.getUsername());
        datasource.setPassword(multiDataSourcePropertiesSecond.getPassword());
        datasource.setDriverClassName(multiDataSourcePropertiesSecond.getDriverClassName());
        // configuration
        datasource.setInitialSize(multiDataSourcePropertiesSecond.getInitialSize());
        datasource.setMinIdle(multiDataSourcePropertiesSecond.getMinIdle());
        datasource.setMaxActive(multiDataSourcePropertiesSecond.getMaxActive());
        datasource.setMaxWait(multiDataSourcePropertiesSecond.getMaxWait());
        datasource.setTimeBetweenEvictionRunsMillis(multiDataSourcePropertiesSecond.getTimeBetweenEvictionRunsMillis());
        datasource.setMinEvictableIdleTimeMillis(multiDataSourcePropertiesSecond.getMinEvictableIdleTimeMillis());
        datasource.setValidationQuery(multiDataSourcePropertiesSecond.getValidationQuery());
        datasource.setTestWhileIdle(multiDataSourcePropertiesSecond.isTestWhileIdle());
        datasource.setTestOnBorrow(multiDataSourcePropertiesSecond.isTestOnBorrow());
        datasource.setTestOnReturn(multiDataSourcePropertiesSecond.isTestOnReturn());
        datasource.setPoolPreparedStatements(multiDataSourcePropertiesSecond.isPoolPreparedStatements());
        datasource.setMaxPoolPreparedStatementPerConnectionSize(multiDataSourcePropertiesSecond
                .getMaxPoolPreparedStatementPerConnectionSize());
        // 处理filters，移除wall和stat过滤器以避免SQL解析器检查Doris特定语法（如MATCH_ANY）
        // wall过滤器会进行SQL防火墙检查，stat过滤器会合并SQL并解析，两者都不支持Doris语法
        String filters = multiDataSourcePropertiesSecond.getFilters();
        if (filters != null && !filters.isEmpty()) {
            // 移除wall和stat过滤器
            filters = filters.replaceAll("wall,?", "").replaceAll(",wall", "");
            filters = filters.replaceAll("stat,?", "").replaceAll(",stat", "");
            filters = filters.replaceAll(",,+", ","); // 移除多个连续逗号
            filters = filters.trim();
            if (filters.startsWith(",")) {
                filters = filters.substring(1);
            }
            if (filters.endsWith(",")) {
                filters = filters.substring(0, filters.length() - 1);
            }
        }
        try {
            if (filters != null && !filters.isEmpty()) {
                datasource.setFilters(filters);
            } else if (multiDataSourcePropertiesSecond.getFilters() != null && !multiDataSourcePropertiesSecond.getFilters().isEmpty()) {
                // 如果原始filters不为空但处理后为空，说明只包含wall和stat，则不设置filters
                String originalFilters = multiDataSourcePropertiesSecond.getFilters();
                if (!originalFilters.matches("^\\s*(wall|stat)(\\s*,\\s*(wall|stat))?\\s*$")) {
                    datasource.setFilters(originalFilters);
                }
            }
        } catch (SQLException e) {
            logger.error("druid configuration initialization filter", e);
        }
        // 禁用SQL防火墙和统计SQL合并，因为Doris使用MySQL协议但有自己的语法（如MATCH_ANY）
        String connectionProperties = multiDataSourcePropertiesSecond.getConnectionProperties();
        if (connectionProperties == null || connectionProperties.isEmpty()) {
            connectionProperties = "druid.wall.check=false;druid.stat.mergeSql=false";
        } else {
            if (!connectionProperties.contains("druid.wall.check")) {
                connectionProperties += ";druid.wall.check=false";
            }
            if (!connectionProperties.contains("druid.stat.mergeSql")) {
                connectionProperties += ";druid.stat.mergeSql=false";
            }
        }
        datasource.setConnectionProperties(connectionProperties);

        return datasource;
    }

    @Bean(name = "sqlSessionFactoryDoris")
    public SqlSessionFactory sqlSessionFactoryDoris(@Qualifier("dataSourceDoris") DataSource dataSource) throws Exception {
        SqlSessionFactoryBean bean = new SqlSessionFactoryBean();
        bean.setDataSource(dataSource);
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        bean.setMapperLocations(resolver.getResources("classpath*:mybatis/doris/**/*-mapper.xml"));
        bean.setTypeAliasesPackage("com.yq.travel.entity.domain,com.yq.travel.entity.query");
        // 配置MyBatis配置项
        org.apache.ibatis.session.Configuration configuration = new org.apache.ibatis.session.Configuration();
        configuration.setCacheEnabled(false);
        configuration.setDefaultStatementTimeout(600000);
        configuration.setLazyLoadingEnabled(true);
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.setUseGeneratedKeys(false);
        configuration.setJdbcTypeForNull(JdbcType.NULL);
        configuration.setLogImpl(org.apache.ibatis.logging.slf4j.Slf4jImpl.class);
        bean.setConfiguration(configuration);
        return bean.getObject();
    }

    @Bean(name = "sqlSessionTemplateDoris")
    public SqlSessionTemplate sqlSessionTemplateDoris(@Qualifier("sqlSessionFactoryDoris") SqlSessionFactory sqlSessionFactory) throws Exception {
        return new SqlSessionTemplate(sqlSessionFactory);
    }

    @Bean(name = "dataSourceTransactionManagerDoris")
    public DataSourceTransactionManager dataSourceTransactionManagerDoris(@Qualifier("dataSourceDoris") DataSource dataSource) {
        return new DataSourceTransactionManager(dataSource);
    }

    @Bean(name = "transactionTemplateDoris")
    public TransactionTemplate transactionTemplateDoris(@Qualifier("dataSourceTransactionManagerDoris") DataSourceTransactionManager dataSourceTransactionManager) {
        TransactionTemplate transactionTemplate = new TransactionTemplate(dataSourceTransactionManager);
        transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        return transactionTemplate;
    }

}
