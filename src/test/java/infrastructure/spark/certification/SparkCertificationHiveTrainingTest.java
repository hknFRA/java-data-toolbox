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
import org.apache.spark.sql.*;
import org.apache.spark.sql.types.DataTypes;
import org.assertj.core.api.Assertions;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import tools.logger.Slf4jWithLogback;

import java.io.File;
import java.io.IOException;
import java.util.Map;

class SparkCertificationHiveTrainingTest {


    @RegisterExtension
    public static PreparedDbExtension db =
            EmbeddedPostgresExtension.preparedDatabase(
                    FlywayPreparer.forClasspathLocation("db-testing/postgres/migration"));

    JdbcSecrets secrets = JdbcSecrets.getJdbcSecrets(db.getTestDatabase());
    String url = secrets.url();
    String id = secrets.id();
    String pass = "";

    static SparkSession spark = SparkCore.getUnitTestSparkSessionWithHive();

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
    void test_spark_write_insertInto() {
        // hierarchy : catalog.schema.table
        // native catalog.schemas
        // spark_schema.default
        // global_temp

        // given
        Dataset<Row> df1 = spark.read().option("header", true).csv("src/test/resources/samples/s1.csv")
                .withColumn("population", functions.col("population").cast(DataTypes.LongType));
        String tableFqn = "my_table";
        df1.write().mode(SaveMode.Overwrite).saveAsTable(tableFqn);
        df1.createOrReplaceTempView("tmp_view");

        // when
        spark.catalog().listCatalogs().show(false);
        spark.catalog().listDatabases().show(false);
        spark.catalog().listTables().show(false);
        // DataFrameWriterV1
        df1.write().mode(SaveMode.Overwrite).saveAsTable(tableFqn);
        df1.write().mode(SaveMode.Append).insertInto(tableFqn);
        // DataFrameWriterV2
        // df1.writeTo(tableFqn).append();

        // then
        Dataset<Row> df2 = spark.read().table(tableFqn);
        Assertions.assertThat(df2.count()).isEqualTo(6L);
    }







    @Test
    void test_spark_range_3_repartition_with_2_coalesce_then_skew_data() {
        // each partition will create N files (bucket)
        // coalesce() redisposition locale des partitions sans exploration / équilibrage des rows

        // given
        // df -> 1 partition + 2 rows with same (id, 0)
        Dataset<Long> df1 = spark.range(1)
                .unionByName(spark.range(1))
                .repartition(2)
                .unionByName(spark.range(2, 100));
        Dataset<Row> df2 = df1.withColumn("random", functions.random().multiply(1000));

        // when
        df1.rdd().getNumPartitions();
        Dataset<Row> dfCoalesce = df2.coalesce(2);
        dfCoalesce.rdd().getNumPartitions();
        dfCoalesce.createOrReplaceTempView("df");
        Dataset<Row> dfSpi = spark.sql("select spark_partition_id() , count(*) as c_ from df group by spark_partition_id()");
        dfSpi.show(false);

        // then
        Long c1 = dfSpi.collectAsList().getFirst().getAs("c_");
        Long c2 = dfSpi.collectAsList().getLast().getAs("c_");
        Assertions.assertThat(c1).isNotCloseTo(c2, Offset.offset(50L));
    }


    @Test
    void test_spark_range_3_repartition_with_2_repartition_then_well_balanced_data() {
        // each partition will create N files (bucket)

        // given
        // df -> 1 partition + 2 rows with same (id, 0)
        Dataset<Long> df1 = spark.range(1)
                .unionByName(spark.range(1))
                .repartition(2)
                .unionByName(spark.range(2, 100));
        Dataset<Row> df2 = df1.withColumn("random", functions.random().multiply(1000));

        // when
        Dataset<Row> df = df2.repartition(2);
        df.createOrReplaceTempView("df");
        Dataset<Row> dfSpi = spark.sql("select spark_partition_id() , count(*) as c_ from df group by spark_partition_id()");
        dfSpi.show(false);

        // then
        Long c1 = dfSpi.collectAsList().getFirst().getAs("c_");
        Long c2 = dfSpi.collectAsList().getLast().getAs("c_");
        Assertions.assertThat(c1).isCloseTo(c2, Offset.offset(5L));
    }


    @Test
    void test_spark_write_cluster() {
        // given
        Dataset<Row> df1 = spark.read().option("header", true).csv("src/test/resources/samples/s11_others_contries.csv")
                .withColumn("population", functions.col("population").cast(DataTypes.LongType));

        // when
        df1.write().mode(SaveMode.Overwrite).clusterBy("continent", "pays").saveAsTable("table_bucket_pays");

        // then

    }

    @Test
    void test_http_call_spark_ui() {
        String sparkEnv = SparkCore.getEnvironmentFromSparkUI(spark);
        System.out.println(sparkEnv);
        Assertions.assertThat(sparkEnv).isNotEmpty();
    }


    @Test
    void test_write_n_partition_parquet() throws IOException {
        // given
        int numPartitions = 10;
        Dataset<Long> df = spark.range(1, 1000).repartition(numPartitions);
        String dir = "./local/file-1";
        FileUtils.deleteDirectory(new File(dir));

        // when
        df.write().mode(SaveMode.Overwrite).parquet(dir);

        // then
        int filesCount = FileUtils.listFiles(new File(dir), new String[]{"parquet"}, false).size();
        Assertions.assertThat(filesCount).isEqualTo(numPartitions);
    }


    @Test
    void test_write_n_partition_parquet_then_read() throws IOException {
        // WARNING : number of parquet partition not necessary number of read spark partition
        // check spark.default.parallelism
        // spark.default.parallelism = N in local[N]

        // given
        int numPartitions = 10;
        String dir = "./local/file-1";
        FileUtils.deleteDirectory(new File(dir));

        // when
        Dataset<Long> df = spark.range(1, 1000).repartition(numPartitions);
        df.write().mode(SaveMode.Overwrite).parquet(dir);
        Dataset<Row> dfRead = spark.read().parquet(dir);

        // then
        Assertions.assertThat(dfRead.rdd().getNumPartitions()).isEqualTo(spark.sparkContext().defaultParallelism());
    }

}