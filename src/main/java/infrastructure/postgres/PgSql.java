package infrastructure.postgres;

import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

@Slf4j
public class PgSql {

    public static String SQL_DATABASE_STATS_SESSIONS = "select sessions from pg_stat_database where datname = '%s'";

    public static long getSessionsOnDatabase(NamedParameterJdbcTemplate jdbc, String database) {
        long l = (long) jdbc.getJdbcTemplate().queryForMap(String.format(SQL_DATABASE_STATS_SESSIONS, database)).get("sessions");
        log.info("Sessions on database : {}", l);
        return l;
    }

}
