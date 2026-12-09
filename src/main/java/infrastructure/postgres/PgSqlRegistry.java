package infrastructure.postgres;

public enum PgSqlRegistry {
    SQL_DATABASE_STATS_SESSIONS("select sessions from pg_stat_database where datname = '%s'"),

    SQL_SHOW_MAX_CONNECTIONS("show max_connections");

    private final String sql;

    PgSqlRegistry(String SQL) {
        this.sql = SQL;
    }

    public String getSql() {
        return sql;
    }
}