package com.toyproject.filestatrefactor.common.init.connectors;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;
import org.springframework.web.client.RestClient;

/**
 * 애플리케이션 기동 시 Debezium Oracle 커넥터를 Kafka Connect 에 자동 등록한다.
 *
 * <p>개발자가 별도로 {@code curl} 로 커넥터를 등록할 필요 없이
 * {@code docker compose up} → {@code bootRun} 만으로 CDC 파이프라인이 구성되도록 한다.</p>
 *
 * <p>Kafka Connect 가 아직 준비되지 않은 상태에서 앱이 먼저 뜰 수 있으므로
 * REST 가 응답할 때까지 폴링한 뒤, {@code PUT /connectors/{name}/config} 로 멱등하게 등록한다.
 * ({@code PUT} 은 이미 등록된 커넥터가 있어도 설정을 갱신하므로 중복 등록 에러가 발생하지 않는다.)</p>
 */
@Slf4j
@Component
@Profile("local")
@RequiredArgsConstructor
public class DebeziumConnectorInitializer implements ApplicationRunner {

    private final ConnectorProperties properties;
    private final ObjectMapper objectMapper;

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.isEnabled()) {
            log.info("Debezium connector auto-registration disabled. skip.");
            return;
        }

        try {
            JsonNode connectorDefinition = loadConnectorDefinition();
            String connectorName = connectorDefinition.get("name").asText();
            JsonNode config = connectorDefinition.get("config");

            RestClient restClient = RestClient.builder()
                    .baseUrl(properties.getUrl())
                    .build();

            awaitConnectReady(restClient);
            registerConnector(restClient, connectorName, config);

            log.info("Debezium connector '{}' registered.", connectorName);
        } catch (Exception e) {
            // 커넥터 등록 실패가 앱 기동 자체를 막지 않도록 경고만 남긴다.
            log.warn("Failed to auto-register Debezium connector. "
                    + "Register it manually if CDC is required. cause={}", e.getMessage(), e);
        }
    }

    private JsonNode loadConnectorDefinition() throws Exception {
        ClassPathResource resource = new ClassPathResource(properties.getConnectorConfigPath());
        try (var in = resource.getInputStream()) {
            String json = StreamUtils.copyToString(in, StandardCharsets.UTF_8);
            return objectMapper.readTree(json);
        }
    }

    /**
     * Kafka Connect REST 가 응답할 때까지 설정된 타임아웃 범위 내에서 폴링한다.
     */
    private void awaitConnectReady(RestClient restClient) throws InterruptedException {
        long deadline = System.currentTimeMillis() + properties.getReadyTimeout().toMillis();
        long pollMillis = properties.getPollInterval().toMillis();
        int attempt = 0;

        while (System.currentTimeMillis() < deadline) {
            attempt++;
            try {
                restClient.get()
                        .uri("/connectors")
                        .retrieve()
                        .toBodilessEntity();
                log.info("Kafka Connect is ready. (attempt={})", attempt);
                return;
            } catch (Exception e) {
                log.info("Waiting for Kafka Connect... (attempt={}, url={})",
                        attempt, properties.getUrl());
                Thread.sleep(pollMillis);
            }
        }

        throw new IllegalStateException(
                "Kafka Connect did not become ready within " + properties.getReadyTimeout());
    }

    /**
     * {@code PUT /connectors/{name}/config} 로 멱등하게 커넥터를 등록/갱신한다.
     */
    private void registerConnector(RestClient restClient, String connectorName, JsonNode config) {
        restClient.put()
                .uri("/connectors/{name}/config", connectorName)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .body(config.toString())
                .retrieve()
                .toBodilessEntity();
    }
}
