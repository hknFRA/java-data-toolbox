package infrastructure.spark.certification;

import com.holdenkarau.spark.testing.JavaDatasetSuiteBase;
import infrastructure.jdbc.JdbcSecrets;
import infrastructure.jdbc.JdbcTemplateClients;
import infrastructure.postgres.PgCore;
import infrastructure.spark.SparkCore;
import infrastructure.spark.SparkPg;
import io.zonky.test.db.postgres.embedded.FlywayPreparer;
import io.zonky.test.db.postgres.junit5.EmbeddedPostgresExtension;
import io.zonky.test.db.postgres.junit5.PreparedDbExtension;
import org.apache.commons.io.FileUtils;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.SaveMode;
import org.apache.spark.sql.SparkSession;
import org.apache.spark.sql.catalyst.analysis.NoSuchTableException;
import org.apache.spark.util.LongAccumulator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import tools.logger.Slf4jWithLogback;

import java.io.File;
import java.util.Map;

class SparkCertificationSparkContextTest {


    @RegisterExtension
    public static PreparedDbExtension db =
            EmbeddedPostgresExtension.preparedDatabase(
                    FlywayPreparer.forClasspathLocation("db-testing/postgres/migration"));

    JdbcSecrets secrets = JdbcSecrets.getJdbcSecrets(db.getTestDatabase());
    String url = secrets.url();
    String id = secrets.id();
    String pass = "";

    static SparkSession spark = SparkCore.getUnitTestSparkSession();

    NamedParameterJdbcTemplate namedParameterJdbcTemplate = JdbcTemplateClients.getNamedParameterJdbcTemplate(url, id, pass, PgCore.ORG_POSTGRESQL_DRIVER);

    JavaDatasetSuiteBase javaDatasetSuiteBase = new JavaDatasetSuiteBase();

    @BeforeEach
    void beforeEach() {
        Slf4jWithLogback.changeLevel(Map.of(
                "org.apache.spark", "OFF",
                "org.apache.parquet.hadoop", "OFF",
                "org.apache.hadoop.mapreduce", "OFF",
                "org.apache.parquet", "OFF"
        ));
        FileUtils.deleteQuietly(new File("./work"));
        Dataset<Row> df = spark.read().option("header", true).csv("src/test/resources/samples/s1.csv");
        SparkPg.write(df, url, id, pass, "public", "table_countries", SaveMode.Overwrite, 10);
    }

    @AfterAll
    static void afterAll() {
        spark.stop();
    }


    @Test
    void test_spark_context() throws NoSuchTableException {


        LongAccumulator acc = spark.sparkContext().longAccumulator();
        acc.add(1);
        acc.add(1);
        acc.add(1);
        acc.add(1);
        acc.add(1);
        System.out.println(acc.value());

        spark.range(100).isLocal();
    }


    // explode
    // DataFrame orders has column items (array<string>). One row has items = [] (an empty array) and another has items = ["sku1", "sku2"]. The following code runs:
    //result = orders.select("order_id", explode(col("items")).alias("item"))
    //Which two statements correctly describe result? (Choose 2 answers)

    // spark pandas to_spark ?
    // broadcast variable

    // saprkcontext.broadcast
    // What is the primary motivation for using a broadcast variable instead of relying on Spark's default task closure mechanism to make a value available to executors?
    // E) It caches a read-only copy of the value once per executor, avoiding the cost of
    //resending that same value with every task needing it.

    // .writeTo().overwritePartitions()
    // spark.sql.sources.partitionOverwriteMode
    // hint force boradcast quoi qu'il arrive ?


    // The following PySpark code runs against a Spark Connect endpoint:
    //df = spark.read.table("sales")
    //df2 = df.filter(df.amount > 100).select("id", "amount")
    //Before df2 reaches the Spark Connect server, how is this chain of filter and select calls represented on the wire?
    // spark connect
    // As an unresolved logical plan built from the DataFrame API calls, encoded with
    //Protocol Buffers and sent over a gRPC connection to the server.

    // drop on non-existing column ?

    // isEmpty() pourquoi optimal ?

    // https://luminousmen.com


}