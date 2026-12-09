package infrastructure.jdbc;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import infrastructure.postgres.PgSql;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * generic wrapper of jdbc template
 * compatible with : postgres, duckdb
 */
public class JdbcTemplateClients {

    private static final Logger log = LoggerFactory.getLogger(JdbcTemplateClients.class);

    public static NamedParameterJdbcTemplate getNamedParameterJdbcTemplate(String url,
                                                                           String id,
                                                                           String pass,
                                                                           String driver) {

        HikariDataSource hikariDataSource = getHikariDataSource(url, id, pass, driver);
        NamedParameterJdbcTemplate jdbc = new NamedParameterJdbcTemplate(hikariDataSource);
        long maxConnections = PgSql.getMaxConnections(jdbc);
        log.info("get JDBC client OK. Max connections: {}", maxConnections);
        return jdbc;
    }

    public static HikariDataSource getHikariDataSource(String url,
                                                       String id,
                                                       String pass,
                                                       String driver) {

        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setJdbcUrl(url);
        hikariConfig.setUsername(id);
        hikariConfig.setPassword(pass);
        hikariConfig.setDriverClassName(driver);
        return new HikariDataSource(hikariConfig);
    }

}
