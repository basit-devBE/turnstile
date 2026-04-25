package turnstile.json;

import static turnstile.testkit.Assert.*;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import turnstile.testkit.Test;

public class JsonTest {
    @Test
    public void parsesEveryKindOfValue() {
        Map<String, Object> m = Json.parseObject(
                "{\"s\":\"hi\",\"n\":42,\"neg\":-7,\"d\":1.5,\"t\":true,\"f\":false,\"z\":null,\"a\":[1,[2]],\"o\":{}}");
        equal("hi", m.get("s"));
        equal(42L, m.get("n"));
        equal(-7L, m.get("neg"));
        equal(new BigDecimal("1.5"), m.get("d"));
        equal(Boolean.TRUE, m.get("t"));
        equal(Boolean.FALSE, m.get("f"));
        isTrue(m.containsKey("z") && m.get("z") == null);
        equal(List.of(1L, List.of(2L)), m.get("a"));
        equal(Map.of(), m.get("o"));
    }

    @Test
    public void keepsKeyOrder() {
        equal(List.of("b", "a", "c"), List.copyOf(Json.parseObject("{\"b\":1,\"a\":2,\"c\":3}").keySet()));
    }

    @Test
    public void handlesEscapes() {
        equal("a\"b\\c/d\n\t\u00e9", Json.parse("\"a\\\"b\\\\c\\/d\\n\\t\\u00e9\""));
    }

    @Test
    public void rejectsMalformedInput() {
        for (String bad : Arrays.asList("", "{", "[1,]", "{\"a\":1,}", "{\"a\" 1}", "01", "1.", "-", "tru", "\"x",
                "{\"a\":1}x", "{\"a\":1,\"a\":2}", "\"\\q\"", "\"\u0001\"", "99999999999999999999", "{a:1}")) {
            throwsA(JsonException.class, () -> Json.parse(bad));
        }
    }

    @Test
    public void refusesDeepNesting() {
        String deep = "[".repeat(100) + "]".repeat(100);
        throwsA(JsonException.class, () -> Json.parse(deep));
    }

    @Test
    public void parseObjectRefusesOtherValues() {
        throwsA(JsonException.class, () -> Json.parseObject("[1]"));
    }

    @Test
    public void writesAndReadsBack() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", "VIP \"front\"\nrow");
        m.put("price", 15000L);
        m.put("on_sale", true);
        m.put("seats", List.of("A-1", "A-2"));
        m.put("note", null);
        m.put("ratio", new BigDecimal("0.25"));
        String text = Json.write(m);
        equal("{\"name\":\"VIP \\\"front\\\"\\nrow\",\"price\":15000,\"on_sale\":true,\"seats\":[\"A-1\",\"A-2\"],\"note\":null,\"ratio\":0.25}", text);
        equal(m, Json.parseObject(text));
    }

    @Test
    public void writerRefusesUnknownTypes() {
        throwsA(JsonException.class, () -> Json.write(Map.of("x", new Object())));
        throwsA(JsonException.class, () -> Json.write(Map.of(1, "x")));
    }
}
