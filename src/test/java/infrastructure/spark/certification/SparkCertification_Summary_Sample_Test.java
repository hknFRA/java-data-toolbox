package infrastructure.spark.certification;

import infrastructure.spark.SparkCore;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.SparkSession;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

public class SparkCertification_Summary_Sample_Test {

    static SparkSession spark = SparkCore.getUnitTestSparkSession();

    @AfterAll
    static void afterAll() {
        spark.stop();
    }

    @Test
    void test_sample() {
        Dataset<Row> df = spark.read().option("header", true).csv("src/test/resources/samples/s11_others_contries.csv");
        df.sample(0.5).show(false);
        df.sample(false, 0.9).show(false);

        // allow duplicates
        df.sample(true, 0.9).show(false);

        // always same seed so always same sample
        df.sample(false, 0.9, 123).show(false);
        df.sample(false, 0.9, 123).show(false);
    }

    @Test
    void test_summary() {
        Dataset<Row> df = spark.read().option("header", true).csv("src/test/resources/samples/s11_others_contries.csv");
        df.summary().show(false);
    }


}
