package com.toyproject.filestatrefactor.file.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.toyproject.filestatrefactor.stat.application.FileStatDeltaService;
import com.toyproject.filestatrefactor.stat.domain.StatDelta;
import com.toyproject.filestatrefactor.stat.domain.UserStatDelta;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class FileChangeCdcConsumerTest {

    static final String FILES = "file-stat.FILE_STAT.FILES";

    @Mock
    FileStatDeltaExtractor deltaExtractor;

    @Mock
    FileStatDeltaService fileStatDeltaService;

    FileChangeCdcConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new FileChangeCdcConsumer(new ObjectMapper(), deltaExtractor, fileStatDeltaService);
    }

    @Test
    @DisplayName("delta 를 topic-partition-offset 이벤트 키로 기록한다")
    void recordsWithEventKey() {
        List<UserStatDelta> deltas = List.of(new UserStatDelta(1L, new StatDelta(1, 100, 0, 0)));
        given(deltaExtractor.extract(any())).willReturn(deltas);

        consumer.consume(new ConsumerRecord<>(FILES, 2, 17L, "key", """
                {"before":null,"after":{"ID":"10","USER_ID":"1","FILE_STATUS":"ACTIVE"},"op":"c"}
                """));

        then(fileStatDeltaService).should().record(FILES + "-2-17", deltas);
    }

    @Test
    @DisplayName("delta 가 없으면 기록하지 않는다")
    void noDelta() {
        given(deltaExtractor.extract(any())).willReturn(List.of());

        consumer.consume(new ConsumerRecord<>(FILES, 0, 0L, "key", """
                {"before":{"ID":"10","USER_ID":"1","FILE_STATUS":"ACTIVE"},
                 "after":{"ID":"10","USER_ID":"1","FILE_STATUS":"ACTIVE"},"op":"u"}
                """));

        then(fileStatDeltaService).should(never()).record(any(), any());
    }

    @Test
    @DisplayName("tombstone(null 값)은 건너뛴다")
    void tombstone() {
        consumer.consume(new ConsumerRecord<>(FILES, 0, 0L, "key", null));

        then(deltaExtractor).should(never()).extract(any());
        then(fileStatDeltaService).should(never()).record(any(), any());
    }
}
