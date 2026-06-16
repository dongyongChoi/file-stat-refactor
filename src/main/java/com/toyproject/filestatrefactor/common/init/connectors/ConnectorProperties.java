package com.toyproject.filestatrefactor.common.init.connectors;

import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Kafka Connect(Debezium) 커넥터 자동 등록 관련 설정.
 *
 * <pre>
 * app:
 *   connect:
 *     enabled: true
 *     url: http://localhost:8083
 *     connector-config-path: connectors/oracle-connector.json
 *     ready-timeout: 120s
 *     poll-interval: 3s
 * </pre>
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.connect")
public class ConnectorProperties {

    /**
     * 커넥터 자동 등록 활성화 여부.
     */
    private boolean enabled = true;

    /**
     * Kafka Connect REST 엔드포인트.
     */
    private String url = "http://localhost:8083";

    /**
     * classpath 기준 커넥터 정의 JSON 경로.
     */
    private String connectorConfigPath = "connectors/oracle-connector.json";

    /**
     * Kafka Connect 가 준비될 때까지 대기하는 최대 시간.
     */
    private Duration readyTimeout = Duration.ofSeconds(120);

    /**
     * Kafka Connect 준비 상태를 확인하는 폴링 간격.
     */
    private Duration pollInterval = Duration.ofSeconds(3);
}
