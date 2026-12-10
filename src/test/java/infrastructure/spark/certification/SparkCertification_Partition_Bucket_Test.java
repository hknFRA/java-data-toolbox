package infrastructure.spark.certification;

import infrastructure.jdbc.JdbcSecrets;
import infrastructure.spark.SparkCore;
import infrastructure.spark.SparkPg;
import io.zonky.test.db.postgres.embedded.FlywayPreparer;
import io.zonky.test.db.postgres.junit5.EmbeddedPostgresExtension;
import io.zonky.test.db.postgres.junit5.PreparedDbExtension;
import org.apache.commons.io.FileUtils;
import org.apache.spark.sql.*;
import org.apache.spark.sql.types.DataTypes;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import tools.logger.Slf4jWithLogback;

import java.io.File;
import java.util.Map;

class SparkCertification_Partition_Bucket_Test {


    @RegisterExtension
    public static PreparedDbExtension db =
            EmbeddedPostgresExtension.preparedDatabase(
                    FlywayPreparer.forClasspathLocation("db-testing/postgres/migration"));

    JdbcSecrets secrets = JdbcSecrets.getJdbcSecrets(db.getTestDatabase());
    String url = secrets.url();
    String id = secrets.id();
    String pass = "";

    static SparkSession spark = SparkCore.getUnitTestSparkSessionWithHive();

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
        // pourquoi les nombre de parttions ne sont pas les mêmes
        // combien de partitions par executor
        // spark spark_partition_id not equals getNumPartitions
        // https://stackoverflow.com/questions/77189559/why-df-rdd-getnumpartitions-return-number-of-partitions-different-than-f-spark
        // https://stackoverflow.com/questions/24622108/apache-spark-the-number-of-cores-vs-the-number-of-executors
        // https://stackoverflow.com/questions/37871194/how-to-tune-spark-executor-number-cores-and-executor-memory
        // https://www.reddit.com/r/AskProgramming/comments/nqowet/apple_m1_how_many_threads_per_core/
        // sysctl -a | grep machdep.cpu
        // https://www.google.com/search?q=java+thread+vs+cpu+thread&client=safari&hs=3H5q&sca_esv=b6a03ae6987bbec6&rls=en&biw=1656&bih=881&sxsrf=AKL5yDjtqT5FCYqySN6JXi0BhQe3Rk4CaA%3A1795868546217&ei=gscKa4rsDJGSkdUPg7-lgAY&uact=5&oq=java+thread+vs+cpu+thread&gs_lp=Egxnd3Mtd2l6LXNlcnAiGWphdmEgdGhyZWFkIHZzIGNwdSB0aHJlYWQyBBAAGB4yBRAAGO8FMgUQABjvBTIFEAAY7wUyBRAAGO8FMgUQABjvBUi8PlD_FFjjOHABeACQAQCYAbYBoAHcBKoBAzQuMrgBA8gBAPgBAZgCBaAC6QPCAggQABjvBRiwA5gDAIgGAZAGBZIHAzMuMqAH3hSyBwMyLjK4B-IDwgcDMi01yAcVgAgB&sclient=gws-wiz-serp

        // given
        // df -> 1 partition + 2 rows with same (id, 0)
        Dataset<Long> df1 = spark.range(1)
                .unionByName(spark.range(2, 100))
                .unionByName(spark.range(1))
                .repartition(1);
        Dataset<Row> df2 = df1.withColumn("random", functions.random().multiply(1000));

        // when
        String table = "table_range_random";
        df2.write().mode(SaveMode.Overwrite)
                .bucketBy(10, "id")
                .sortBy("id")
                .saveAsTable(table);

        // number of files
        // bucketBy() create files <= parameter bucket
        int filesCount = FileUtils.listFiles(new File("./hive-warehouse/table_range_random"), new String[]{"parquet"}, false).size();
        Assertions.assertThat(filesCount).isLessThanOrEqualTo(10);

        // check (id, 0) is from same partition file
        Dataset<Row> dfPartitionId = spark.sql("select *, input_file_name() from table_range_random where id = 0");
        long count = dfPartitionId.select("id", "input_file_name()").distinct().count();
        Assertions.assertThat(count).isEqualTo(1L);
    }


    @Test
    void test_spark_write_n_partition_bucketBy_range() {
        // each partition will create N files (bucket)

        // given
        // df -> 1 partition + 2 rows with same (id, 0)
        Dataset<Long> df1 = spark.range(1)
                .unionByName(spark.range(1))
                .repartition(2)
                .unionByName(spark.range(2, 100));
        Dataset<Row> df2 = df1.withColumn("random", functions.random().multiply(1000));

        // when
        String table = "table_range_random_2";
        df2.write().mode(SaveMode.Overwrite)
                .bucketBy(10, "id")
                .sortBy("id")
                .saveAsTable(table);

        // number of files
        // bucketBy() create files <= parameter bucket
        int filesCount = FileUtils.listFiles(new File("./hive-warehouse/table_range_random_2"), new String[]{"parquet"}, false).size();
        Assertions.assertThat(filesCount).isGreaterThan(10); // 3 partitions + 2 small (1 bucket each) + 1 big (10 bucket)

        // check (id, 0) is from same partition file
        Dataset<Row> dfPartitionId = spark.sql("select *, input_file_name() from table_range_random_2 where id = 0");
        long count = dfPartitionId.select("id", "input_file_name()").distinct().count();
        Assertions.assertThat(count).isEqualTo(2L);
    }

}