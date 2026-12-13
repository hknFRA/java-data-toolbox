package infrastructure.postgres;

import infrastructure.jdbc.JdbcTemplateClients;
import org.postgresql.PGProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;

public class PgCore {

    private static final Logger log = LoggerFactory.getLogger(PgCore.class);

    // safe driver name
    public static final String ORG_POSTGRESQL_DRIVER = org.postgresql.Driver.class.getCanonicalName();

    public static NamedParameterJdbcTemplate getJdbc(String url,
                                                     String id,
                                                     String pass) {
        NamedParameterJdbcTemplate jdbc = JdbcTemplateClients.getNamedParameterJdbcTemplate(url, id, pass, ORG_POSTGRESQL_DRIVER);
        long maxConnections = PgSql.getMaxConnections(jdbc);
        log.info("get JDBC client OK. Max connections: {}", maxConnections);
        return jdbc;
    }

    public static void isPgPropertiesValid(Properties properties) {
        List<String> values = Arrays
                .stream(PGProperty.values())
                .map(PGProperty::getName)
                .toList();

        List<String> list = properties.values().stream().map(Object::toString).toList();
        if (!new HashSet<>(values).containsAll(list)) {
            throw new RuntimeException("unknown pg property detected");
        }
    }


}
