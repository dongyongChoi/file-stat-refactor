package com.toyproject.filestatrefactor.file.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.toyproject.filestatrefactor.stat.application.FileStatDeltaService;
import com.toyproject.filestatrefactor.stat.domain.UserStatDelta;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * FILES 테이블 CDC 이벤트를 받아 사용자별 통계 delta 를 기록한다. (기존 MyBatis interceptor 역할)
 *
 * <p>통계에 필요한 상태와 소유자는 모두 FILES 에 있고, 크기는 FILE_HIST 조회로 얻으므로
 * FILE_HIST·FOLDER 토픽은 구독하지 않는다.</p>
 *
 * <p>ack-mode 가 record 라 delta 기록이 커밋된 뒤 오프셋이 커밋된다. 그 사이에 죽으면 같은 레코드를
 * 다시 받지만, {@code topic-partition-offset} 이벤트 키의 유니크 제약으로 delta 는 한 번만 남는다.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FileChangeCdcConsumer {

    private final ObjectMapper objectMapper;
    private final FileStatDeltaExtractor deltaExtractor;
    private final FileStatDeltaService fileStatDeltaService;

    @KafkaListener(topics = "${app.debezium.topics.files}")
    public void consume(ConsumerRecord<String, String> record) {
        log.debug("CDC event received. topic={}, partition={}, offset={}, key={}, payload={}",
                record.topic(), record.partition(), record.offset(), record.key(), record.value());

        DebeziumChangeEvent.parse(objectMapper, record.value()).ifPresentOrElse(
                event -> recordDeltas(record, event),
                () -> log.debug("Tombstone skipped. topic={}, offset={}", record.topic(), record.offset())
        );
    }

    private void recordDeltas(ConsumerRecord<String, String> record, DebeziumChangeEvent event) {
        List<UserStatDelta> deltas = deltaExtractor.extract(event);
        if (deltas.isEmpty()) {
            return;
        }
        fileStatDeltaService.record(eventKey(record), deltas);
    }

    static String eventKey(ConsumerRecord<?, ?> record) {
        return record.topic() + "-" + record.partition() + "-" + record.offset();
    }
}
