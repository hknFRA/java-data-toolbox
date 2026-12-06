package infrastructure.spark;

import infrastructure.HttpClients;
import org.apache.commons.io.FileUtils;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.SparkSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.JacksonUtils;

import java.io.File;
import java.io.IOException;

/// * spark conf programmatic interface \
/// {@link org.apache.spark.sql.internal.SQLConf$}
public class SparkCore {


    private static final Logger log = LoggerFactory.getLogger(SparkCore.class);

    public static SparkSession getUnitTestSparkSession(String cores) {
        log.info("start unit test spark session with cores");
        return SparkSession.builder()
                .appName("unit-test-spark-session")
                .master("local[%s]".formatted(cores))
                .getOrCreate();
    }


    /// verify available core
    /// {@code sysctl -a | grep machdep.cpu}
    public static SparkSession getUnitTestSparkSession() {
        log.info("start unit test spark session");
        return SparkSession.builder()
                .appName("unit-test-spark-session")
                .master("local[1]")
                .getOrCreate();
    }

    /// * warehouse (aka datastore) \
    /// contains data files
    /// not use spark default 'spark-warehouse'
    /// avoid conflicts with default values and in-memory catalog who use default spark-warehouse
    ///
    /// * metastore \
    /// contains data localization to tell where are data files to spark session
    /// default : metastore_db
    public static SparkSession getUnitTestSparkSessionWithHive() {
        log.info("start unit test spark session with hive");
        return SparkSession.builder()
                .appName("unit-test-spark-session-hive")
                .master("local[1]")
                .enableHiveSupport()
                .config("spark.sql.warehouse.dir", "./hive-warehouse")
                .getOrCreate();
    }


    /// * install iceberg spark dependency \
    /// maven : org.apache.iceberg:iceberg-spark-runtime \
    /// should install {@link org.apache.iceberg.spark.extensions.IcebergSparkSessionExtensions}
    /// * links \
    /// [medium](https://medium.com/@tglawless/apache-spark-structured-streaming-in-pyspark-with-apache-iceberg-kafka-5df6e929185f)
    /// [medium](https://medium.com/@ishan.das387/local-iceberg-with-java-and-spark-164e0ba3801a)
    /// [clickhouse](https://clickhouse.com/resources/engineering/apache-iceberg-local-pyspark)
    public static SparkSession getUnitTestSparkSessionWithIceberg() {
        return SparkSession.builder()
                .appName("unit-test-spark-session-hive")
                .master("local[1]")
                // iceberg extension
                .config("spark.sql.extensions", "org.apache.iceberg.spark.extensions.IcebergSparkSessionExtensions")
                // dynamic key conf 'sandbox'
                .config("spark.sql.catalog.sandbox", "org.apache.iceberg.spark.SparkCatalog")
                .config("spark.sql.catalog.sandbox.type", "hadoop")
                .config("spark.sql.catalog.sandbox.warehouse", "./iceberg-warehouse")
                .getOrCreate();
    }

    /// 2 level of spark installation
    /// * Java Maven : build spark application. only maven dependency not pull all spark components
    /// * Spark distribution : contains all spark component (spark-shell, spark-sql CLI, spark-history-server)
    ///
    /// [luminousmen](https://luminousmen.com/post/spark-history-server-and-monitoring-jobs-performance/) \
    /// [japila](https://books.japila.pl/apache-spark-internals/history-server/configuration-properties) \
    /// [spark](https://spark.apache.org/docs/latest/monitoring.html#spark-history-server-configuration-options)
    public static SparkSession getUnitTestSparkSessionWithHiveAndLogs() {
        log.info("start unit test spark session with hive and logs dirs");

        String sparkEventLogs = "./spark-event";
        try {
            FileUtils.forceMkdir(new File(sparkEventLogs));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        return SparkSession.builder()
                .appName("unit-test-spark-session-hive")
                .master("local[1]")
                .enableHiveSupport()
                .config("spark.sql.warehouse.dir", "./hive-warehouse")
                .config("spark.eventLog.enabled", true)
                .config("spark.eventLog.dir", sparkEventLogs)
                .getOrCreate();
    }

    public static Object getColumnValue(Dataset<Row> df, String columnName) {
        return df.selectExpr(columnName)
                .limit(1)
                .collectAsList()
                .getFirst()
                .get(0);
    }


    /// call local spark ui to get environment \
    /// resolve dynamically spark ui URL \
    /// return more infos than {@link org.apache.spark.SparkConf#toDebugString()} \
    /// [link](https://stackoverflow.com/a/76165958/6215824)
    public static String getEnvironmentFromSparkUI(SparkSession spark) {
        String uiUrl = spark.sparkContext().uiWebUrl().get();
        String appId = spark.sparkContext().applicationId();
        String url = uiUrl + "/api/v1/applications/" + appId + "/environment";
        String response = HttpClients.sendSimpleRequest(url);
        return JacksonUtils.OBJECT_MAPPER.readTree(response).toPrettyString();
    }
}
