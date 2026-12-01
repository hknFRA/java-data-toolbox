package infrastructure.spark.certification;

import infrastructure.spark.SparkCore;
import org.apache.commons.io.FileUtils;
import org.apache.spark.sql.*;
import org.apache.spark.sql.streaming.OutputMode;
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

/// todo
/// spark streaming an partitioning when reading data
/// spark.conf.set("spark.sal.sources.partitionOverwriteMode" "dynamic")


class SparkCertificationStreamingFilesTest {

    // spark
    SparkSession spark = SparkCore.getUnitTestSparkSession("4");
    String checkpointDir = "./spark-streaming-checkpoint";

    @BeforeEach
    void beforeEach() {
        Slf4jWithLogback.changeLevel(Map.of(
                "org.apache.spark", "OFF",
                "org.apache.parquet.hadoop", "OFF",
                "org.apache.hadoop.mapreduce", "OFF",
                "org.apache.parquet", "OFF"
        ));
        FileUtils.deleteQuietly(new File("./work"));
        FileUtils.deleteQuietly(new File(checkpointDir));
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

    @Test
    void test_sparkstream_rate() throws TimeoutException, StreamingQueryException {
        // todo
        //.withWatermark();
        //.outputMode()

        // context
        // Simulated input dataframe
        // use checkpoint to save offset in writeStream

        // given
        Dataset<Row> dfInRate = spark.readStream()
                .format("rate")
                .option("rowsPerSecond", 1000)
                .load()
                .repartition(1)
                .withColumn("random", functions.random().multiply(100));

        // warning : with rate, 1st batch return empty df
        dfInRate.writeStream()
                .trigger(Trigger.AvailableNow())
                .format("console")
                .option("truncate", false)
                .option("checkpointLocation", checkpointDir)
                .start()
                .awaitTermination();

        // consume
        dfInRate
                .withWatermark("timestamp", "20 microseconds")
                .groupBy(functions.window(functions.col("timestamp"), "3 microseconds"))
                .agg(functions.sum("random"))
                .writeStream()
                .trigger(Trigger.AvailableNow())
                .outputMode(OutputMode.Append())
                .format("console")
                .option("truncate", false)
                .option("checkpointLocation", checkpointDir)
                .start()
                .awaitTermination();
    }

    @Test
    void test_sparkstream_rate_with_watermark_and_state_store() throws StreamingQueryException, TimeoutException {
        // todo
    }

}