package com.toyproject.filestatrefactor.file.infrastructure.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Debezium 변경 이벤트 envelope({@code before}, {@code after}, {@code op}).
 *
 * <p>커넥터는 {@code value.converter.schemas.enable=false}, {@code decimal.handling.mode=string} 으로 설정되어
 * Oracle {@code NUMBER(19)} 컬럼도 {@code "123"} 같은 문자열로 들어온다. 숫자 노드로 오는 경우도 함께 처리한다.</p>
 *
 * @param op     c(insert), u(update), d(delete), r(snapshot read)
 * @param before 변경 전 행. insert/snapshot 이면 null
 * @param after  변경 후 행. delete 면 null
 */
public record DebeziumChangeEvent(String op, JsonNode before, JsonNode after) {

    /**
     * Kafka 레코드 값을 파싱한다. delete 뒤에 오는 tombstone(null 값)은 빈 값으로 돌려준다.
     */
    public static Optional<DebeziumChangeEvent> parse(ObjectMapper objectMapper, String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            JsonNode root = objectMapper.readTree(value);
            // schemas.enable=true 로 바뀌어도 동작하도록 payload 래핑을 벗긴다.
            if (root.has("payload")) {
                root = root.get("payload");
            }
            if (root == null || root.isNull()) {
                return Optional.empty();
            }
            return Optional.of(new DebeziumChangeEvent(
                    root.path("op").asText(null),
                    nullIfMissing(root.get("before")),
                    nullIfMissing(root.get("after"))
            ));
        } catch (Exception e) {
            throw new IllegalArgumentException("Debezium 이벤트를 파싱할 수 없습니다. value=" + value, e);
        }
    }

    /**
     * 행({@code before} 또는 {@code after})에서 정수 컬럼을 읽는다. 행이나 값이 없으면 빈 값.
     */
    public static Optional<Long> readLong(JsonNode row, String column) {
        if (row == null) {
            return Optional.empty();
        }
        JsonNode node = row.get(column);
        if (node == null || node.isNull()) {
            return Optional.empty();
        }
        if (node.isNumber()) {
            return Optional.of(node.longValue());
        }
        String text = node.asText().trim();
        if (text.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new BigDecimal(text).longValueExact());
    }

    /**
     * 행에서 문자열 컬럼을 읽는다. 행이나 값이 없으면 빈 값.
     */
    public static Optional<String> readText(JsonNode row, String column) {
        if (row == null) {
            return Optional.empty();
        }
        JsonNode node = row.get(column);
        if (node == null || node.isNull()) {
            return Optional.empty();
        }
        return Optional.of(node.asText());
    }

    private static JsonNode nullIfMissing(JsonNode node) {
        return node == null || node.isNull() ? null : node;
    }
}
