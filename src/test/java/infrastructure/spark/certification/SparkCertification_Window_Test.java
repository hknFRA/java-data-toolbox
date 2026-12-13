package infrastructure.spark.certification;

import infrastructure.spark.SparkCore;
import org.apache.spark.sql.Column;
import org.apache.spark.sql.SparkSession;
import org.apache.spark.sql.functions;
import org.junit.jupiter.api.AfterAll;


/*
windowSpec = Window.partitionBy(“department“).orderBy(col(“score“).desc())
peopleDF.withColumn(“score“
, explode(col(“score“)))
.select(col(“department“),col(“name“),dense
_
rank()
.over(windowSpec).alias(“rank“),max(col(“score“))
.over(windowSpec).alias(“highest“))
.where(col(“rank“) == 1)
.drop(“rank“)
.orderBy(“department“)
.show()
 */


public class SparkCertification_Window_Test {

    static SparkSession spark = SparkCore.getUnitTestSparkSession();

    private Column col(String colName) {
        return functions.col(colName);
    }

    @AfterAll
    static void afterAll() {
        spark.stop();
    }

}
