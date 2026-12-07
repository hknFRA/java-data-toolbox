package infrastructure.spark.certification;

import infrastructure.spark.SparkCore;
import org.apache.commons.io.FileUtils;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.SparkSession;
import org.apache.spark.sql.functions;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.logger.Slf4jWithLogback;

import java.io.File;
import java.util.Map;
import java.util.concurrent.ExecutionException;


// https://spark.apache.org/docs/latest/sql-performance-tuning.html
public class SparkCertificationShuffle_AQE {

    // spark
    static SparkSession spark = SparkCore.getUnitTestSparkSessionWithIceberg();

    @BeforeEach
    void beforeEach() throws ExecutionException, InterruptedException {
        Slf4jWithLogback.changeLevel(Map.of(
                "org.apache.spark", "OFF",
                "org.apache.parquet.hadoop", "OFF",
                "org.apache.hadoop.mapreduce", "OFF",
                "org.apache.parquet", "OFF"
        ));

        // clean checkpoint
        FileUtils.deleteQuietly(new File("./work"));
    }


    @AfterAll
    static void afterAll() {
        spark.stop();
    }


    @Test
    void test_read_AQE_enabled_shuffle_200() {
        // https://spark.apache.org/docs/latest/sql-performance-tuning.html
        // spark AQE detect small input file
        // skip spark.sql.shuffle.partitions
        // automatic coalesce to minimum partition

        // given
        spark.conf().set("spark.sql.adaptive.enabled", true);
        spark.conf().set("spark.sql.shuffle.partitions", 200);
        Dataset<Row> df = spark.read().option("header", true).option("inferSchema", true).csv("src/test/resources/samples/s11_others_contries.csv");
        df.printSchema();
        System.out.println(df.rdd().getNumPartitions());

        // when
        Dataset<Row> agg = df.groupBy("continent").agg(functions.sum("population"));
        agg.show();
        agg.printSchema();
        System.out.println(agg.rdd().getNumPartitions());

        // then
        Assertions.assertThat(agg.rdd().getNumPartitions()).isNotEqualTo(200);
    }

    @Test
    void test_read_AQE_disabled_shuffle_200() {
        // aggregation --> wide operation
        // trigger shuffle
        // result have spark.sql.shuffle.partitions (200 default)

        // given
        spark.conf().set("spark.sql.adaptive.enabled", false);
        spark.conf().set("spark.sql.shuffle.partitions", 200);
        Dataset<Row> df = spark.read().option("header", true).option("inferSchema", true).csv("src/test/resources/samples/s11_others_contries.csv");
        df.printSchema();
        System.out.println(df.rdd().getNumPartitions());

        // when
        Dataset<Row> agg = df.groupBy("continent").agg(functions.sum("population"));
        agg.show();
        agg.printSchema();
        System.out.println(agg.rdd().getNumPartitions());

        // then
        Assertions.assertThat(agg.rdd().getNumPartitions()).isEqualTo(200);
    }


}
