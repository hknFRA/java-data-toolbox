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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import tools.logger.Slf4jWithLogback;

import java.io.File;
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

    SparkSession spark = SparkCore.getUnitTestSparkSessionWithHive();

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
    void test_spark_write_bucket() {
        // given
        Dataset<Row> df1 = spark.read().option("header", true).csv("src/test/resources/samples/s11_others_contries.csv")
                .withColumn("population", functions.col("population").cast(DataTypes.LongType));

        // when
        df1.write().mode(SaveMode.Overwrite).bucketBy(2, "pays").sortBy("population").saveAsTable("table_bucket_pays");

        // then

    }


    @Test
    void test_spark_write_bucket_range() {
        System.out.println(spark.sparkContext().getConf().toDebugString());

        String sparkEnv = SparkCore.getEnvironmentFromSparkUI(spark);
        System.out.println(sparkEnv);

        // given
        Dataset<Long> df1 = spark.range(10000).unionByName(spark.range(1));
        Dataset<Row> df2 = df1.withColumn("random", functions.random().multiply(1000));

        // when
        df2.write().mode(SaveMode.Overwrite)
                .bucketBy(10, "id")
                .sortBy("random")
                .saveAsTable("table_range_random");
        Dataset<Row> table = spark.read().table("table_range_random");

        // number of partitions
        Dataset<Row> dfPart = spark.sql("select distinct spark_partition_id() as spi from table_range_random order by spi asc");
        dfPart.show();
        System.out.println(dfPart.rdd().getNumPartitions());

        spark.sql("select *, spark_partition_id() from table_range_random where id = 0").show();

        // then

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

}