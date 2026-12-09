package infrastructure.postgres;

import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.rowset.SqlRowSet;

import static infrastructure.postgres.PgSqlRegistry.SQL_SHOW_MAX_CONNECTIONS;

@Slf4j
public class PgSql {

    public static long getSessionsOnDatabase(NamedParameterJdbcTemplate jdbc, String database) {
        String sql = PgSqlRegistry.SQL_DATABASE_STATS_SESSIONS.getSql();
        long l = (long) jdbc.getJdbcTemplate().queryForMap(String.format(sql, database)).get("sessions");
        log.info("Sessions on database : {}", l);
        return l;
    }

    public static long getMaxConnections(NamedParameterJdbcTemplate jdbc) {
        String sql = SQL_SHOW_MAX_CONNECTIONS.getSql();
        SqlRowSet sqlRowSet = jdbc.getJdbcTemplate().queryForRowSet(String.format(sql));
        sqlRowSet.next();
        return sqlRowSet.getLong(1);
    }

}
