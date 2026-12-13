package infrastructure.spark.certification;

import infrastructure.spark.SparkCore;
import org.apache.spark.sql.*;
import org.apache.spark.sql.types.DataTypes;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;


// sort_array()


public class SparkCertification_ComplexTypes_Test {

    static SparkSession spark = SparkCore.getUnitTestSparkSession();

    private Column col(String colName) {
        return functions.col(colName);
    }

    @AfterAll
    static void afterAll() {
        spark.stop();
    }

    @Test
    void test_list() {
        Dataset<Row> df = spark.read().option("header", true).csv("src/test/resources/samples/s13_others_contries_with_text.csv");
        df.cache();
        df.show(false);

        // split
        // value to array
        // get item on array
        Dataset<Row> dfPopultation = df.withColumn("split", functions.split(functions.col("population"), " "))
                .withColumn("size", functions.array_size(functions.col("split")))
                .withColumn("item", functions.col("split")
                        .getItem(functions.col("size").minus(1L))
                        .cast(DataTypes.LongType));
        dfPopultation.show(false);
        dfPopultation.printSchema();

        // explode
        // default column name --> 'col'
        df.withColumn("split", functions.split(functions.col("population"), " "))
                .withColumn("explode", functions.explode(functions.col("split")))
                .show(false);
        Dataset<Row> dfSelectExplode = df.withColumn("split", functions.split(functions.col("population"), " "))
                .select(functions.explode(col("split")));
        Assertions.assertThat(dfSelectExplode.columns()[0]).isEqualTo("col");

        // array contains
        df.withColumn("split", functions.split(functions.col("population"), " "))
                .withColumn("array_contains", functions.array_contains(functions.col("split"), "100000"))
                .show(false);

        // array_size == size
        // array_size = array ONLY
        // size = array OR map
        df.withColumn("split", functions.split(functions.col("population"), " "))
                .withColumn("array_size", functions.array_size(functions.col("split")))
                .withColumn("size", functions.size(functions.col("split")))
                .show(false);

    }
}
