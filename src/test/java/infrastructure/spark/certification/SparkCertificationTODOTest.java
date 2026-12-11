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
import org.apache.spark.api.java.function.ReduceFunction;
import org.apache.spark.sql.*;
import org.apache.spark.sql.api.java.UDF1;
import org.apache.spark.sql.types.DataTypes;
import org.apache.spark.sql.types.StructType;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import tools.logger.Slf4jWithLogback;

import java.io.File;
import java.util.*;
import java.util.stream.Stream;

class SparkCertificationTODOTest {

    // todo
    // saprk default paralleisme == cores ?
    // intersect()
    // functions.grouping_id()
    // dfFinal.rollup()
    // dfFinal.cube()
    // explode
    // arrays
    // lists
    // array_contains()


    /// spark streaming an partitioning when reading data
    /// spark.conf.set("spark.sal.sources.partitionOverwriteMode" "dynamic")

    // // todo streaming
    //    //.withWatermark("timestamp", "1 second")
    //    //.dropDuplicatesWithinWatermark("value_str")

    // watermark

    // todo
    // pandas API
    // python udf

    // todo
    // time functions
    // from_unixtime
}