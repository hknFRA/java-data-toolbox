package infrastructure.spark.certification;

import infrastructure.kafka.KafkaClients;
import infrastructure.kafka.KafkaCore;
import infrastructure.spark.SparkCore;
import org.apache.commons.io.FileUtils;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.spark.sql.*;
import org.apache.spark.sql.catalyst.analysis.NoSuchTableException;
import org.apache.spark.sql.catalyst.analysis.TableAlreadyExistsException;
import org.apache.spark.sql.streaming.OutputMode;
import org.apache.spark.sql.streaming.StreamingQueryException;
import org.apache.spark.sql.streaming.Trigger;
import org.apache.spark.sql.types.DataTypes;
import org.apache.spark.sql.types.StructType;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import tools.logger.Slf4jWithLogback;

import java.io.File;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

import static infrastructure.spark.certification.SparkCertificationStreamingKafkaTest.TOPIC_SPARK;

@EmbeddedKafka(topics = {TOPIC_SPARK})
class SparkCertificationIcebergTest {

    // kafka
    boolean kafkaClientsOK;
    static KafkaConsumer<String, String> kafkaConsumer;
    static KafkaProducer<String, String> kafkaProducer;
    static AdminClient kafkaAdmin;
    static String servers;
    static final String TOPIC_SPARK = "my-topic-spark-test";

    // spark
    static SparkSession spark = SparkCore.getUnitTestSparkSessionWithIceberg();
    String checkpointDir = "./spark-streaming-checkpoint";
    String outDir = "./local/file-streaming-iceberg";

    // iceberg
    String appendTable = "sandbox.schema.kafka_to_iceberg_steaming_table_append";
    String completeTable = "sandbox.schema.kafka_to_iceberg_steaming_table_complete";
    String appendTableDir = "./iceberg-warehouse/schema/kafka_to_iceberg_steaming_table_append";
    String completeTableDir = "./iceberg-warehouse/schema/kafka_to_iceberg_steaming_table_complete";

    @BeforeEach
    void beforeEach(EmbeddedKafkaBroker broker) throws ExecutionException, InterruptedException {
        Slf4jWithLogback.changeLevel(Map.of(
                "org.apache.spark", "OFF",
                "org.apache.parquet.hadoop", "OFF",
                "org.apache.hadoop.mapreduce", "OFF",
                "org.apache.parquet", "OFF"
        ));
        FileUtils.deleteQuietly(new File("./work"));

        // inject kafka broker from before all
        if (!kafkaClientsOK) {
            // producer
            Map<String, Object> producerProps = KafkaTestUtils.producerProps(broker);
            servers = producerProps.get(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG).toString();
            kafkaProducer = KafkaClients.getSimpleProducer(servers);

            // consumer
            Map<String, Object> consumerProps = KafkaTestUtils.consumerProps(broker, UUID.randomUUID().toString(), false);
            kafkaConsumer = KafkaClients.getSimpleConsumer(consumerProps.get(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG).toString(), List.of(TOPIC_SPARK));

            kafkaAdmin = AdminClient.create(Collections.singletonMap(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG,
                    consumerProps.get(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG).toString()));

            kafkaClientsOK = true;
        }

        KafkaCore.purgeTopic(kafkaAdmin, TOPIC_SPARK);

        // clean checkpoint
        FileUtils.deleteQuietly(new File(checkpointDir));
        FileUtils.deleteQuietly(new File(outDir));
        FileUtils.deleteQuietly(new File(appendTableDir));
        FileUtils.deleteQuietly(new File(completeTableDir));
    }


    @AfterAll
    static void afterAll() {
        kafkaConsumer.close();
        kafkaProducer.close();
        kafkaAdmin.close();
        spark.stop();
    }


    @Test
    void test_write_to_iceberg_tables_V1() throws TimeoutException, StreamingQueryException, ExecutionException, InterruptedException, NoSuchTableException, TableAlreadyExistsException {
        // https://iceberg.apache.org/docs/latest/spark-writes/#writing-with-dataframes
        // V1

        spark.range(0, 100)
                .write()
                .mode(SaveMode.Overwrite)
                .format("iceberg")
                .saveAsTable("sandbox.schema.ice_range");

        Dataset<Row> df = spark.read().table("sandbox.schema.ice_range");
        df.show();
        Assertions.assertThat(df.count()).isEqualTo(100L);
    }

    @Test
    void test_write_to_iceberg_tables_V2() throws NoSuchTableException {
        // V2
        // must create table before write
        Dataset<Long> dfV2 = spark.range(0, 100);
        dfV2.writeTo("sandbox.schema.ice_range_v2").using("iceberg").createOrReplace();
        dfV2.writeTo("sandbox.schema.ice_range_v2").using("iceberg").overwritePartitions();

        // then
        Dataset<Row> df = spark.read().table("sandbox.schema.ice_range_v2");
        df.show();
        Assertions.assertThat(df.count()).isEqualTo(100);
    }

    @Test
    void test_read_kafka_write_aggregation_iceberg_complete() throws ExecutionException, InterruptedException, TimeoutException, StreamingQueryException {
        // https://iceberg.apache.org/docs/latest/spark-structured-streaming/#streaming-writes

        spark.conf().set("spark.sql.shuffle.partitions", "1");

        // given
        StructType structType = new StructType()
                .add("id", DataTypes.LongType)
                .add("uuid", DataTypes.StringType);
        String tableFqn = completeTable;
        String batchUuidCol = "batchUuid";
        Dataset<Row> datasource = spark.readStream()
                .format("kafka")
                .option("kafka.bootstrap.servers", servers)
                .option("startingOffsets", "earliest")
                .option("subscribe", TOPIC_SPARK)
                .load()
                .selectExpr("*", "spark_partition_id() as spi", "CAST(key AS STRING) as key_str", "CAST(value AS STRING) as value_str")
                .withColumn("value_struct", functions.from_json(new Column("value_str"), structType))
                .drop("key", "value", "value_str")
                .selectExpr("*", "value_struct.*");

        // batch 0
        {
            String batchUuid = UUID.randomUUID().toString();
            KafkaCore.injectDataToTopic(kafkaProducer, TOPIC_SPARK);

            datasource
                    .withColumn(batchUuidCol, functions.lit(batchUuid))
                    // agg
                    //.withWatermark("timestamp", "10 minutes")
                    .groupBy(functions.col(batchUuidCol))
                    .agg(functions.count(batchUuidCol))
                    // write
                    .writeStream()
                    .format("iceberg")
                    .outputMode(OutputMode.Complete())
                    .trigger(Trigger.AvailableNow())
                    .option("checkpointLocation", checkpointDir)
                    .toTable(tableFqn)
                    .awaitTermination();

            // then
            Dataset<Row> dfResult = spark.read().format("iceberg").table(tableFqn);
            dfResult.show();
        }

        // batch 1
        {
            String batchUuid = UUID.randomUUID().toString();
            KafkaCore.injectDataToTopic(kafkaProducer, TOPIC_SPARK);
            KafkaCore.injectDataToTopic(kafkaProducer, TOPIC_SPARK);
            KafkaCore.injectDataToTopic(kafkaProducer, TOPIC_SPARK);
            datasource
                    .withColumn(batchUuidCol, functions.lit(batchUuid))
                    // agg
                    //.withWatermark("timestamp", "10 minutes")
                    .groupBy(functions.col(batchUuidCol))
                    .agg(functions.count(batchUuidCol))
                    // write
                    .writeStream()
                    .format("iceberg")
                    .outputMode(OutputMode.Complete())
                    .trigger(Trigger.AvailableNow())
                    .option("checkpointLocation", checkpointDir)
                    .toTable(tableFqn)
                    .awaitTermination();

            // then
            Dataset<Row> dfResult = spark.read().format("iceberg").table(tableFqn);
            dfResult.show();
        }
    }


    @Test
    void test_read_kafka_write_iceberg_append() throws
            ExecutionException, InterruptedException, TimeoutException, StreamingQueryException {

        // given
        StructType structType = new StructType()
                .add("id", DataTypes.LongType)
                .add("uuid", DataTypes.StringType);
        Dataset<Row> datasource = spark.readStream()
                .format("kafka")
                .option("kafka.bootstrap.servers", servers)
                .option("startingOffsets", "earliest")
                .option("subscribe", TOPIC_SPARK)
                .load()
                .selectExpr("*", "spark_partition_id() as spi", "CAST(key AS STRING) as key_str", "CAST(value AS STRING) as value_str")
                .withColumn("value_struct", functions.from_json(new Column("value_str"), structType))
                .drop("key", "value", "value_str")
                .selectExpr("*", "value_struct.*");

        // batch 0
        {
            KafkaCore.injectDataToTopic(kafkaProducer, TOPIC_SPARK);

            datasource
                    .writeStream()
                    .format("iceberg")
                    .outputMode(OutputMode.Append())
                    .trigger(Trigger.AvailableNow())
                    .option("checkpointLocation", checkpointDir)
                    .toTable(appendTable)
                    .awaitTermination();

            // then
            Dataset<Row> dfResult = spark.read().format("iceberg").table(appendTable);
            Assertions.assertThat(dfResult.count()).isEqualTo(10L);
        }

        // batch 1
        {
            KafkaCore.injectDataToTopic(kafkaProducer, TOPIC_SPARK);
            KafkaCore.injectDataToTopic(kafkaProducer, TOPIC_SPARK);
            KafkaCore.injectDataToTopic(kafkaProducer, TOPIC_SPARK);
            KafkaCore.injectDataToTopic(kafkaProducer, TOPIC_SPARK);

            datasource
                    .writeStream()
                    .format("iceberg")
                    .outputMode(OutputMode.Append())
                    .trigger(Trigger.AvailableNow())
                    .option("checkpointLocation", checkpointDir)
                    .toTable(appendTable)
                    .awaitTermination();

            // then
            Dataset<Row> dfResult = spark.read().format("iceberg").table(appendTable);
            Assertions.assertThat(dfResult.count()).isEqualTo(50L);
        }

    }

}