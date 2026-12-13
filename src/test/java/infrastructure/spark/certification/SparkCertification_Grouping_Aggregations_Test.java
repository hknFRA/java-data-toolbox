package infrastructure.spark.certification;

import infrastructure.spark.SparkCore;
import org.apache.spark.sql.*;
import org.apache.spark.sql.types.DataTypes;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Objects;

public class SparkCertification_Grouping_Aggregations_Test {

    static SparkSession spark = SparkCore.getUnitTestSparkSession();

    @AfterAll
    static void afterAll() {
        spark.stop();
    }


    @Test
    void test_pivot_agg() {
        // 1
        // given
        Dataset<Row> df1 = spark.read().option("header", true).csv("src/test/resources/samples/s11_others_contries.csv");

        // 1
        // pivot table
        Dataset<Row> dfPivot = df1.groupBy("continent")
                .pivot("pays")
                .agg(functions.count("ville"));
        dfPivot.show();

        // then
        Assertions.assertThat(dfPivot.count()).isEqualTo(3L);
        Assertions.assertThat(dfPivot.columns().length).isEqualTo(7L); // 6 cities cols + 1 group col

        // 2
        // right enrich pivot dataframe / NO SHUFFLE
        String[] cols = dfPivot.columns();
        String groupCol = cols[0];
        ArrayList<Column> pivotCols = new ArrayList<>(Arrays.stream(cols).filter(s -> !Objects.equals(s, groupCol)).map(Column::new).toList());
        Column rightSum = pivotCols.stream().reduce(functions::try_add).orElseThrow();
        Dataset<Row> dfPivotSumRight = dfPivot.na().fill(0L).withColumn("sum", rightSum);
        dfPivotSumRight.show();

        // 3
        // bottom enrich pivot dataframe / NO SHUFFLE
        String[] rightColsString = dfPivotSumRight.columns();
        ArrayList<Column> rightCols = new ArrayList<>(Arrays.stream(rightColsString).filter(s -> !Objects.equals(s, groupCol)).map(Column::new).toList());
        ArrayList<Column> bottomSums = new ArrayList<>();
        rightCols.forEach(column -> bottomSums.add(functions.sum(column).as(column.toString())));
        Dataset<Row> dfPivotSumBottom = dfPivotSumRight
                .select(bottomSums.toArray(new Column[0]))
                .withColumn(groupCol, functions.lit(null));
        dfPivotSumBottom.show();

        // 4
        // final df
        Dataset<Row> dfFinal = dfPivotSumRight.unionByName(dfPivotSumBottom);
        dfFinal.show();
        Assertions.assertThat(dfFinal.count()).isEqualTo(4L);
        Assertions.assertThat(dfFinal.columns().length).isEqualTo(8L); // 6 cities cols + 1 group col + 1 right sum col


    }

    @Test
    void test_rollup() {

        Dataset<Row> df1 = spark.read().option("header", true).csv("src/test/resources/samples/s11_others_contries.csv")
                .withColumn("population", new Column("population").cast(DataTypes.LongType));

        Dataset<Row> dfRollup = df1
                .rollup("continent", "pays")
                .agg(functions.count("ville").as("c_"), functions.sum("population").as("sum_"))
                .sort(new Column("sum_").asc(), new Column("pays").desc());

        dfRollup.show(false);

    }

    @Test
    void test_cube() {
        Dataset<Row> df1 = spark.read().option("header", true).csv("src/test/resources/samples/s11_others_contries.csv")
                .withColumn("population", new Column("population").cast(DataTypes.LongType));


        df1.filter("continent = 'EUROPE'")
                .cube("continent", "pays")
                .sum().as("sum_")
                .sort("continent")
                .show();
    }

}
