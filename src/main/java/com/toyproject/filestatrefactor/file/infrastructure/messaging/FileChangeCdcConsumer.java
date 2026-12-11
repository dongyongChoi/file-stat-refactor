package com.toyproject.filestatrefactor.file.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.toyproject.filestatrefactor.stat.application.UserFileStatService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 파일 관련 테이블의 CDC 이벤트를 받아, 영향받은 사용자의 통계를 원장 기준으로 다시 집계한다.
 *
 * <p>ack-mode 가 record 이므로 통계 갱신이 끝난 뒤에 오프셋이 커밋된다. 갱신 중 예외가 나면
 * 기본 에러 핸들러가 같은 레코드를 재시도한다. 재집계 방식이라 재처리되어도 결과는 같다.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FileChangeCdcConsumer {

    private final ObjectMapper objectMapper;
    private final FileChangeUserResolver userResolver;
    private final UserFileStatService userFileStatService;

    @KafkaListener(topics = {
            "${app.debezium.topics.files}",
            "${app.debezium.topics.file-hist}",
            "${app.debezium.topics.folder}"
    })
    public void consume(ConsumerRecord<String, String> record) {
        log.debug("CDC event received. topic={}, partition={}, offset={}, key={}, payload={}",
                record.topic(), record.partition(), record.offset(), record.key(), record.value());

        DebeziumChangeEvent.parse(objectMapper, record.value()).ifPresentOrElse(
                event -> refreshStats(record, event),
                () -> log.debug("Tombstone skipped. topic={}, offset={}", record.topic(), record.offset())
        );
    }

    private void refreshStats(ConsumerRecord<String, String> record, DebeziumChangeEvent event) {
        Set<Long> userIds = userResolver.resolve(record.topic(), event);
        if (userIds.isEmpty()) {
            return;
        }
        log.info("CDC event -> stat refresh. topic={}, offset={}, op={}, userIds={}",
                record.topic(), record.offset(), event.op(), userIds);
        userIds.forEach(userFileStatService::refresh);
    }
}
