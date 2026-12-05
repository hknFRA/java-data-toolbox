package infrastructure.spark.certification;

import infrastructure.kafka.KafkaClients;
import infrastructure.kafka.KafkaCore;
import infrastructure.spark.SparkCore;
import org.apache.commons.io.FileUtils;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.RecordsToDelete;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.SparkSession;
import org.apache.spark.sql.streaming.OutputMode;
import org.apache.spark.sql.streaming.StreamingQuery;
import org.apache.spark.sql.streaming.StreamingQueryException;
import org.apache.spark.sql.streaming.Trigger;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import tools.logger.Slf4jWithLogback;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

import static infrastructure.spark.certification.SparkCertificationStreamingKafkaTest.TOPIC_SPARK;

@EmbeddedKafka(topics = {TOPIC_SPARK})
class SparkCertificationStreamingKafkaTest {

    // params
    static final String TOPIC_SPARK = "my-topic-spark-test";

    // init vars
    boolean kafkaClientsOK;
    static KafkaConsumer<String, String> kafkaConsumer;
    static KafkaProducer<String, String> kafkaProducer;
    static AdminClient kafkaAdmin;
    static String servers;

    // spark
    static SparkSession spark = SparkCore.getUnitTestSparkSession("4");
    String checkpointDir = "./spark-streaming-checkpoint";
    String outDir = "./local/file-123";

    @BeforeEach
    void beforeEach(EmbeddedKafkaBroker broker) throws IOException {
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

        for (int i = 0; i < 2; i++) {
            TopicPartition topicPartition = new TopicPartition(TOPIC_SPARK, i);
            Map<TopicPartition, RecordsToDelete> deleteMap = new HashMap<>();
            deleteMap.put(topicPartition, RecordsToDelete.beforeOffset(-1));
            kafkaAdmin.deleteRecords(deleteMap);
        }

        // clean checkpoint
        FileUtils.deleteQuietly(new File(checkpointDir));
        FileUtils.deleteQuietly(new File(outDir));
    }


    @AfterAll
    static void afterAll() {
        kafkaConsumer.close();
        kafkaProducer.close();
        kafkaAdmin.close();
        spark.stop();
    }


    @Test
    void test_kafka_spark_read_stream() throws IOException, ExecutionException, InterruptedException, TimeoutException, StreamingQueryException {
        // *LEGACY* spark streaming : https://spark.apache.org/docs/latest/streaming-programming-guide.html#note
        // *UP TO DATE* spark structured streaming : https://spark.apache.org/docs/latest/streaming/structured-streaming-kafka-integration.html

        // https://stackoverflow.com/questions/72172035/spark-stuctured-streaming-streamingquery-awaittermination-does-not-exit-after

        // org.apache.spark.sql.AnalysisException: Queries with streaming sources must be executed with writeStream.start(),
        // or from a streaming table or flow definition within a Spark Declarative Pipeline

        // prepare data
        String jsonStr = """
                {"id":"%s" , "uuid":"%s"}""";
        for (int key = 0; key < 100; key++) {
            String uuid = UUID.randomUUID().toString();
            String value = jsonStr.formatted(key, uuid);
            ProducerRecord<String, String> evt = new ProducerRecord<>(TOPIC_SPARK, String.valueOf(key), value);
            KafkaCore.produce(kafkaProducer, evt);
        }

        Dataset<Row> df = spark.readStream()
                .format("kafka")
                .option("kafka.bootstrap.servers", servers)
                .option("startingOffsets", "earliest")
                .option("subscribe", TOPIC_SPARK)
                .load()
                .selectExpr("*", "CAST(key AS STRING) as key_str", "CAST(value AS STRING) as value_str")
                .drop("key", "value");

        StreamingQuery start = df.writeStream()
                .trigger(Trigger.AvailableNow())
                .format("console")
                .option("truncate", false)
                .start();
        start.awaitTermination();

    }


    @Test
    void test_kafka_spark_read_stream_watermark_drop_duplicates() throws IOException, ExecutionException, InterruptedException, TimeoutException, StreamingQueryException {
        // *LEGACY* spark streaming : https://spark.apache.org/docs/latest/streaming-programming-guide.html#note
        // *UP TO DATE* spark structured streaming : https://spark.apache.org/docs/latest/streaming/structured-streaming-kafka-integration.html

        // https://stackoverflow.com/questions/72172035/spark-stuctured-streaming-streamingquery-awaittermination-does-not-exit-after

        // org.apache.spark.sql.AnalysisException: Queries with streaming sources must be executed with writeStream.start(),
        // or from a streaming table or flow definition within a Spark Declarative Pipeline

        ProducerRecord<String, String> lastEvt = KafkaCore.injectDataToTopic(kafkaProducer, TOPIC_SPARK);
        KafkaCore.produce(kafkaProducer, lastEvt);

        // batch 0
        Dataset<Row> df = spark.readStream()
                .format("kafka")
                .option("kafka.bootstrap.servers", servers)
                .option("startingOffsets", "earliest")
                .option("subscribe", TOPIC_SPARK)
                .load()
                .selectExpr("*", "spark_partition_id() as spi", "CAST(key AS STRING) as key_str", "CAST(value AS STRING) as value_str");

        df
                .drop("key", "value")
                .writeStream()
                .outputMode(OutputMode.Append())
                .trigger(Trigger.AvailableNow())
                .format("parquet")
                .option("checkpointLocation", checkpointDir)
                .option("path", outDir)
                .start()
                .awaitTermination();

        if (1 == 2) return;

        // batch 1
        KafkaCore.injectDataToTopic(kafkaProducer, TOPIC_SPARK);
        spark.readStream()
                .format("kafka")
                .option("kafka.bootstrap.servers", servers)
                .option("startingOffsets", "earliest")
                .option("subscribe", TOPIC_SPARK)
                .load()
                .selectExpr("*", "spark_partition_id() as spi", "CAST(key AS STRING) as key_str", "CAST(value AS STRING) as value_str")
                .drop("key", "value")
                .writeStream()
                .outputMode(OutputMode.Append())
                .trigger(Trigger.AvailableNow())
                .format("parquet")
                .option("checkpointLocation", checkpointDir)
                .option("path", outDir)
                .start()
                .awaitTermination();

        // then
        Assertions.assertThat(spark.read().parquet(outDir).count()).isEqualTo(21);
    }


    @Test
    void test() throws TimeoutException, StreamingQueryException, ExecutionException, InterruptedException {
        // batch 0
        spark.readStream()
                .format("kafka")
                .option("kafka.bootstrap.servers", servers)
                .option("startingOffsets", "earliest")
                .option("subscribe", TOPIC_SPARK)
                .load()
                .selectExpr("*", "spark_partition_id() as spi", "CAST(key AS STRING) as key_str", "CAST(value AS STRING) as value_str")
                .drop("key", "value")
                .writeStream()
                .outputMode(OutputMode.Append())
                .trigger(Trigger.AvailableNow())
                .format("parquet")
                .option("checkpointLocation", checkpointDir)
                .option("path", outDir)
                .start()
                .awaitTermination();

        // batch 1
        KafkaCore.injectDataToTopic(kafkaProducer, TOPIC_SPARK);
        spark.readStream()
                .format("kafka")
                .option("kafka.bootstrap.servers", servers)
                .option("startingOffsets", "earliest")
                .option("subscribe", TOPIC_SPARK)
                .load()
                .selectExpr("*", "spark_partition_id() as spi", "CAST(key AS STRING) as key_str", "CAST(value AS STRING) as value_str")
                .drop("key", "value")
                .writeStream()
                .outputMode(OutputMode.Append())
                .trigger(Trigger.AvailableNow())
                .format("parquet")
                .option("checkpointLocation", checkpointDir)
                .option("path", outDir)
                .start()
                .awaitTermination();

        // then
        Assertions.assertThat(spark.read().parquet(outDir).count()).isEqualTo(21);
    }
}