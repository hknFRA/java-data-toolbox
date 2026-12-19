package infrastructure.spark.certification;

import infrastructure.spark.SparkCore;
import org.apache.spark.sql.SparkSession;
import org.junit.jupiter.api.Test;

public class SparkCertification_Dates_Test {

    static SparkSession spark = SparkCore.getUnitTestSparkSession();

    // todo
    // time functions
    // from_unixtime
    // date_sub
    // date_add
    // date_diff

    @Test
    void certification_Window_Test() {
        //functions.to_timestamp()
    }
}
