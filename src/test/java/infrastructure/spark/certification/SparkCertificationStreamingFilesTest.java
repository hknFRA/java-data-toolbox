package infrastructure.spark.certification;

import infrastructure.spark.SparkCore;
import org.apache.commons.io.FileUtils;
import org.apache.spark.sql.*;
import org.apache.spark.sql.streaming.StreamingQuery;
import org.apache.spark.sql.streaming.StreamingQueryException;
import org.apache.spark.sql.streaming.Trigger;
import org.apache.spark.sql.types.StructType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.logger.Slf4jWithLogback;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

class SparkCertificationStreamingFilesTest {

    // spark
    SparkSession spark = SparkCore.getUnitTestSparkSession("4");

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


    @Test
    void test_spark_stream_read_parquet() throws IOException, ExecutionException, InterruptedException, TimeoutException, StreamingQueryException {
        // given
        Dataset<Row> dfIn = spark.range(0, 100)
                .withColumn("random", functions.random().multiply(100))
                .repartition(1);
        dfIn.write().mode(SaveMode.Overwrite).parquet("./local/files-append");
        StructType schema = dfIn.schema();
        String checkpointLocation = "./spark-streaming-checkpoint";

        // when
        Dataset<Row> df = spark.readStream().schema(schema).parquet("./local/files-append").repartition(1);
        StreamingQuery start = df.writeStream()
                .trigger(Trigger.AvailableNow())
                .format("console")
                .option("checkpointLocation", checkpointLocation)
                .option("truncate", false)
                .start();
        start.awaitTermination();

        // append new data
        spark.range(200, 205)
                .withColumn("random", functions.random().multiply(100))
                .repartition(1)
                .write()
                .mode(SaveMode.Append)
                .parquet("./local/files-append");

        // stream append data
        spark.readStream()
                .schema(schema)
                .parquet("./local/files-append")
                .repartition(1)
                .writeStream()
                .trigger(Trigger.AvailableNow())
                .format("console")
                .option("checkpointLocation", checkpointLocation)
                .option("truncate", false)
                .start()
                .awaitTermination();
    }


}