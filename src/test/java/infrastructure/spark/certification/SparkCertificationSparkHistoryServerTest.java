package infrastructure.spark.certification;

import infrastructure.spark.SparkCore;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.SparkSession;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

class SparkCertificationSparkHistoryServerTest {

    static SparkSession spark = SparkCore.getUnitTestSparkSessionWithHiveAndLogs();

    @AfterAll
    static void afterAll() {
        spark.stop();
    }

    @Test
    void test_spark_context() {
        Dataset<Long> df = spark.range(100);
        df.show(false);
    }

}