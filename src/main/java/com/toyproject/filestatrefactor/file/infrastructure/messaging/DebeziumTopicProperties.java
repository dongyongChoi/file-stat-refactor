package com.toyproject.filestatrefactor.file.infrastructure.messaging;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Debezium 이 발행하는 테이블별 토픽 이름.
 *
 * <pre>
 * app:
 *   debezium:
 *     topics:
 *       files: file-stat.FILE_STAT.FILES
 *       file-hist: file-stat.FILE_STAT.FILE_HIST
 *       folder: file-stat.FILE_STAT.FOLDER
 * </pre>
 */
@ConfigurationProperties(prefix = "app.debezium")
public record DebeziumTopicProperties(Topics topics) {

    public record Topics(String files, String fileHist, String folder) {
    }
}
