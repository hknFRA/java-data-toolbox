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
import org.assertj.core.api.Assertions;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import tools.logger.Slf4jWithLogback;

import java.io.File;
import java.util.Map;

class SparkCertificationMultipleCoreTest {

    static SparkSession spark = SparkCore.getUnitTestSparkSession("4");

    @BeforeEach
    void beforeEach() {
        Slf4jWithLogback.changeLevel(Map.of(
                "org.apache.spark", "OFF",
                "org.apache.parquet.hadoop", "OFF",
                "org.apache.hadoop.mapreduce", "OFF",
                "org.apache.parquet", "OFF"
        ));
        FileUtils.deleteQuietly(new File("./work"));
    }

    @AfterAll
    static void afterAll() {
        spark.stop();
    }


    @Test
    void test_spark_range_3_repartition_with_2_cores_write_and_read() {
        // each partition will create N files (bucket)

        // given
        // df -> 1 partition + 2 rows with same (id, 0)
        Dataset<Row> dfIn = spark.range(1)
                .unionByName(spark.range(1))
                .repartition(2)
                .unionByName(spark.range(2, 100))
                .withColumn("random", functions.random().multiply(1000))
                .repartition(6)
                ;
        dfIn.createOrReplaceTempView("dfIn");

        // when 1
        System.out.println(dfIn.rdd().getNumPartitions());
        System.out.println(dfIn.rdd().getStorageLevel());
        dfIn.write().mode(SaveMode.Overwrite).parquet("local/file-3");

        // when 2
        Dataset<Row> dfRead = spark.read().parquet("local/file-3");
        dfRead.createOrReplaceTempView("dfRead");
        System.out.println(dfRead.rdd().getNumPartitions());
        Dataset<Row> dfSpi = spark.sql("select spark_partition_id() , count(*) as c_ from dfRead group by spark_partition_id()");
        dfSpi.show(false);
        spark.sql("select spark_partition_id(), input_file_name(), count(*) as c_ from dfRead group by spark_partition_id(), input_file_name()").show(false);

        // then
        System.out.println();
    }


}