package com.baomidou.mybatisplus.test.extension.parser.cache;

import com.baomidou.mybatisplus.extension.parser.cache.ForyFactory;
import com.baomidou.mybatisplus.extension.parser.cache.ForySerialCaffeineJsqlParseCache;
import com.baomidou.mybatisplus.extension.parser.cache.FstSerialCaffeineJsqlParseCache;
import com.baomidou.mybatisplus.extension.parser.cache.FuryFactory;
import com.baomidou.mybatisplus.extension.parser.cache.FurySerialCaffeineJsqlParseCache;
import com.baomidou.mybatisplus.extension.parser.cache.JsqlParseCache;
import com.github.benmanes.caffeine.cache.Caffeine;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("unit")
class ParserCacheSerializationTest {

    @Test
    void roundTripsStatementWithFory() throws JSQLParserException {
        assertRoundTrip(new ForySerialCaffeineJsqlParseCache(builder -> {
        }));
    }

    @Test
    void roundTripsStatementWithCustomForyFactory() throws JSQLParserException {
        ForyFactory factory = new ForyFactory(builder -> builder.withCodegen(false));
        assertRoundTrip(new ForySerialCaffeineJsqlParseCache(Caffeine.newBuilder().build(), factory));
        assertRoundTrip(new ForySerialCaffeineJsqlParseCache(builder -> builder.maximumSize(10), factory));
    }

    @Test
    void roundTripsStatementWithFst() throws JSQLParserException {
        assertRoundTrip(new FstSerialCaffeineJsqlParseCache(builder -> {
        }));
    }

    @Test
    @SuppressWarnings("deprecation")
    void roundTripsStatementWithFury() throws JSQLParserException {
        assertRoundTrip(new FurySerialCaffeineJsqlParseCache(builder -> {
        }));
    }

    @Test
    @SuppressWarnings("deprecation")
    void roundTripsStatementWithCustomFuryFactory() throws JSQLParserException {
        FuryFactory factory = new FuryFactory(builder -> builder.withCodegen(true));
        assertRoundTrip(new FurySerialCaffeineJsqlParseCache(Caffeine.newBuilder().build(), factory));
        assertRoundTrip(new FurySerialCaffeineJsqlParseCache(builder -> builder.maximumSize(10), factory));
    }

    private void assertRoundTrip(JsqlParseCache cache) throws JSQLParserException {
        String sql = "SELECT t.id FROM t LEFT JOIN u ON t.id = u.id WHERE (t.id = ? OR u.id = ?)";
        Statement statement = CCJSqlParserUtil.parse(sql);
        cache.putStatement(sql, statement);
        Statement restored = cache.getStatement(sql);
        assertThat(restored).isExactlyInstanceOf(statement.getClass()).isNotSameAs(statement)
                .hasToString(statement.toString());
    }
}
