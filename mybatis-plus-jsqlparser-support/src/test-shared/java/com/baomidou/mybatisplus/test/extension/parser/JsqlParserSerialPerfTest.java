package com.baomidou.mybatisplus.test.extension.parser;

import com.baomidou.mybatisplus.extension.parser.cache.ForyFactory;
import com.baomidou.mybatisplus.extension.parser.cache.FstFactory;
import com.baomidou.mybatisplus.extension.parser.cache.FuryFactory;
import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.util.SerializationUtils;

import java.util.Locale;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JSqlParser AST 序列化耗时冒烟测试。纯解析与各序列化组分别预热后计时，Fury 和 Fory 均比较开启与关闭代码生成的耗时。 运行与耗时观测方式见本模块 README「序列化缓存」一节。
 *
 * @author miemie
 * @since 2023-08-03
 */
@Tag("unit")
@Slf4j
class JsqlParserSerialPerfTest {

    private static final int WARMUP_ITERATIONS = 1;
    private static final int MEASUREMENT_ITERATIONS = 1000;
    private static final String SQL = """
            WITH customer_totals AS (
                SELECT o.customer_id,
                       COUNT(DISTINCT o.id) AS order_count,
                       SUM(CASE WHEN p.active = 1 THEN i.quantity * i.unit_price ELSE 0 END) AS total_amount
                FROM orders o
                JOIN order_items i ON i.order_id = o.id
                LEFT JOIN products p ON p.id = i.product_id
                WHERE o.created_at >= ? AND o.status IN ('PAID', 'SHIPPED')
                GROUP BY o.customer_id
                HAVING SUM(i.quantity) >= ?
            ), ranked_customers AS (
                SELECT c.id, c.name, c.region_id, t.order_count, t.total_amount,
                       ROW_NUMBER() OVER (
                           PARTITION BY c.region_id ORDER BY t.total_amount DESC, c.id
                       ) AS rank_in_region
                FROM customers c
                JOIN customer_totals t ON t.customer_id = c.id
                WHERE EXISTS (
                    SELECT 1 FROM customer_tags ct
                    WHERE ct.customer_id = c.id AND ct.tag IN ('ACTIVE', 'VIP')
                )
            )
            SELECT r.name AS region_name, rc.name, rc.order_count, rc.total_amount,
                   COALESCE(s.segment_name, 'standard') AS segment_name
            FROM ranked_customers rc
            JOIN regions r ON r.id = rc.region_id
            LEFT JOIN customer_segments s ON s.customer_id = rc.id AND s.enabled = 1
            WHERE rc.rank_in_region <= ?
              AND NOT EXISTS (
                  SELECT 1 FROM customer_blocks b
                  WHERE b.customer_id = rc.id AND (b.expires_at IS NULL OR b.expires_at > ?)
              )
            ORDER BY r.name, rc.rank_in_region, rc.id""";

    @Test
    @SuppressWarnings("deprecation")
    void shouldSerializeAndDeserializeSqlStatementWithJdkFstFuryAndFory() throws JSQLParserException {
        measureParse();
        measureSerialization("jdk", SerializationUtils::serialize, SerializationUtils::deserialize);

        FstFactory fst = FstFactory.getDefaultFactory();
        measureSerialization("fst", fst::asByteArray, fst::asObject);

        org.apache.fury.logging.LoggerFactory.disableLogging();
        FuryFactory furyWithCodegen = new FuryFactory(builder -> builder.withCodegen(true));
        measureSerialization("fury", furyWithCodegen::serialize, furyWithCodegen::deserialize);

        FuryFactory furyWithoutCodegen = new FuryFactory(builder -> builder.withCodegen(false));
        measureSerialization("fury-no-codegen", furyWithoutCodegen::serialize, furyWithoutCodegen::deserialize);

        ForyFactory foryWithCodegen = new ForyFactory(builder -> builder.withCodegen(true));
        measureSerialization("fory", foryWithCodegen::serialize, foryWithCodegen::deserialize);

        ForyFactory foryWithoutCodegen = new ForyFactory(builder -> builder.withCodegen(false));
        measureSerialization("fory-no-codegen", foryWithoutCodegen::serialize, foryWithoutCodegen::deserialize);
    }

    private void measureParse() throws JSQLParserException {
        long warmupStart = System.nanoTime();
        for (int i = 0; i < WARMUP_ITERATIONS; i++) {
            CCJSqlParserUtil.parse(SQL);
        }

        long start = System.nanoTime();
        for (int i = 0; i < MEASUREMENT_ITERATIONS; i++) {
            CCJSqlParserUtil.parse(SQL);
        }
        long parsed = System.nanoTime();
        log.info("warmup noSerial parse {} ms/op", averageMillis(start - warmupStart, WARMUP_ITERATIONS));
        log.info("noSerial parse {} ms/op", averageMillis(parsed - start, MEASUREMENT_ITERATIONS));
    }

    private void measureSerialization(String name, Function<Statement, byte[]> serializer,
            Function<byte[], Object> deserializer) throws JSQLParserException {
        Statement statement = CCJSqlParserUtil.parse(SQL);
        String expected = statement.toString();

        long warmupStart = System.nanoTime();
        byte[] warmupBytes = serialize(serializer, statement, WARMUP_ITERATIONS);
        long warmupSerialized = System.nanoTime();
        deserialize(deserializer, warmupBytes, WARMUP_ITERATIONS);

        long start = System.nanoTime();
        byte[] bytes = serialize(serializer, statement, MEASUREMENT_ITERATIONS);
        long serialized = System.nanoTime();
        Object restored = deserialize(deserializer, bytes, MEASUREMENT_ITERATIONS);
        long deserialized = System.nanoTime();

        assertThat(restored).isExactlyInstanceOf(statement.getClass()).hasToString(expected);
        log.info(
                "warmup {} serialize {} ms/op / deserialize {} ms/op", name,
                averageMillis(warmupSerialized - warmupStart, WARMUP_ITERATIONS),
                averageMillis(start - warmupSerialized, WARMUP_ITERATIONS));
        log.info(
                "{} serialize {} ms/op / deserialize {} ms/op", name,
                averageMillis(serialized - start, MEASUREMENT_ITERATIONS),
                averageMillis(deserialized - serialized, MEASUREMENT_ITERATIONS));
    }

    private String averageMillis(long elapsedNanos, int iterations) {
        return String.format(Locale.ROOT, "%.3f", elapsedNanos / (1_000_000.0 * iterations));
    }

    private byte[] serialize(Function<Statement, byte[]> serializer, Statement statement, int iterations) {
        byte[] bytes = null;
        for (int i = 0; i < iterations; i++) {
            bytes = serializer.apply(statement);
        }
        return bytes;
    }

    private Object deserialize(Function<byte[], Object> deserializer, byte[] bytes, int iterations) {
        Object restored = null;
        for (int i = 0; i < iterations; i++) {
            restored = deserializer.apply(bytes);
        }
        return restored;
    }
}
