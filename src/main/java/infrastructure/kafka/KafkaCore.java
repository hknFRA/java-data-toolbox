package infrastructure.kafka;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.DescribeTopicsResult;
import org.apache.kafka.clients.admin.RecordsToDelete;
import org.apache.kafka.clients.admin.TopicDescription;
import org.apache.kafka.clients.consumer.ConsumerGroupMetadata;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.KafkaFuture;
import org.apache.kafka.common.TopicPartition;
import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.function.Function;

import static tools.logger.MdcKeys.*;

public class KafkaCore {

    private static final Logger log = LoggerFactory.getLogger(KafkaCore.class);

    /**
     *
     * @param kafkaConsumer
     * @param millisTimeout
     * @param function
     * @param <K> kafka event key type
     * @param <V> kafka event value type
     */
    static public <K, V> void consume(KafkaConsumer<K, V> kafkaConsumer,
                                      long millisTimeout,
                                      Function<ConsumerRecord<K, V>, Boolean> function) {

        // client logs
        ConsumerGroupMetadata consumerGroupMetadata = kafkaConsumer.groupMetadata();
        MDC.put(mdc_kafka_consumer_group.name(), consumerGroupMetadata.groupId());
        MDC.put(mdc_kafka_consumer_group_id.name(), String.valueOf(consumerGroupMetadata.groupInstanceId()));
        MDC.put(mdc_kafka_consumer_member_id.name(), consumerGroupMetadata.memberId());

        long start = System.currentTimeMillis();
        ConsumerRecords<K, V> records = kafkaConsumer.poll(Duration.ofMillis(millisTimeout));
        long end = System.currentTimeMillis() - start;
        MDC.put(mdc_kafka_consumer_poll_time_ms.name(), String.valueOf(end));

        records.forEach(kvConsumerRecord -> {
            // record logs
            MDC.put(mdc_kafka_consumer_topic.name(), kvConsumerRecord.topic());
            MDC.put(mdc_kafka_consumer_partition.name(), String.valueOf(kvConsumerRecord.partition()));
            MDC.put(mdc_kafka_consumer_offset.name(), String.valueOf(kvConsumerRecord.offset()));

            // call
            function.apply(kvConsumerRecord);
        });

        // commit when all messages are correctly processed
        kafkaConsumer.commitSync();
    }


    /**
     * blocking send
     */
    static public <K, V> void produce(KafkaProducer<K, V> kafkaProducer,
                                      ProducerRecord<K, V> producerRecord) throws ExecutionException, InterruptedException {

        long startTime = System.currentTimeMillis();
        Map<String, String> logMdc = new TreeMap<>();

        RecordMetadata recordMetadata = kafkaProducer.send(producerRecord).get();

        // log
        logMdc.put(mdc_kafka_producer_topic.name(), recordMetadata.topic());
        logMdc.put(mdc_kafka_producer_partition.name(), String.valueOf(recordMetadata.partition()));
        logMdc.put(mdc_kafka_producer_offset.name(), String.valueOf(recordMetadata.offset()));
        logMdc.put(mdc_kafka_producer_timestamp.name(), String.valueOf(recordMetadata.timestamp()));
        long endTime = System.currentTimeMillis() - startTime;
        logMdc.put(mdc_kafka_producer_send_time_ms.name(), String.valueOf(endTime));
        logMdc.forEach(MDC::put);
        log.info("kafka message produce ok. time ms : {}", endTime);
    }

    /// test purposes only \
    /// inject some data to kafka topic and get last event injected
    public static @NonNull ProducerRecord<String, String> injectDataToTopic(KafkaProducer<String, String> kafkaProducer, String topic) throws ExecutionException, InterruptedException {
        ProducerRecord<String, String> lastEvt = null;
        String jsonStr = """
                {"id":"%s" , "uuid":"%s"}""";
        for (int key = 0; key < 10; key++) {
            String uuid = UUID.randomUUID().toString();
            String value = jsonStr.formatted(key, uuid);
            ProducerRecord<String, String> evt = new ProducerRecord<>(topic, String.valueOf(key), value);
            KafkaCore.produce(kafkaProducer, evt);
            lastEvt = evt;
        }
        return lastEvt;
    }

    /// purge events for all topic partitions \
    /// kafka partition id start from 0 \
    /// [baeldung](https://www.baeldung.com/java-kafka-partition-count-topic#retrieve-the-partition-number-using-java)
    /// [stackoverflow](https://stackoverflow.com/a/57320474/6215824)
    public static void purgeTopic(AdminClient kafkaAdminClient, String topic) throws ExecutionException, InterruptedException {
        // get total partitions
        DescribeTopicsResult describeTopicsResult = kafkaAdminClient.describeTopics(Collections.singletonList(topic));
        Map<String, KafkaFuture<TopicDescription>> values = describeTopicsResult.topicNameValues();
        int totalPartitions = values.get(topic).get().partitions().size();

        // purge
        for (int i = 0; i < totalPartitions; i++) {
            TopicPartition topicPartition = new TopicPartition(topic, i);
            Map<TopicPartition, RecordsToDelete> deleteMap = new HashMap<>();
            deleteMap.put(topicPartition, RecordsToDelete.beforeOffset(-1));
            kafkaAdminClient.deleteRecords(deleteMap);
        }
    }
}
