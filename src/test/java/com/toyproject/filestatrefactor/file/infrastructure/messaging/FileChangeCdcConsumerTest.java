package com.toyproject.filestatrefactor.file.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.toyproject.filestatrefactor.file.infrastructure.persistence.FileRepository;
import com.toyproject.filestatrefactor.stat.application.UserFileStatService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class FileChangeCdcConsumerTest {

    static final String FILES = "file-stat.FILE_STAT.FILES";
    static final String FILE_HIST = "file-stat.FILE_STAT.FILE_HIST";
    static final String FOLDER = "file-stat.FILE_STAT.FOLDER";

    @Mock
    FileRepository fileRepository;

    @Mock
    UserFileStatService userFileStatService;

    FileChangeCdcConsumer consumer;

    @BeforeEach
    void setUp() {
        DebeziumTopicProperties properties = new DebeziumTopicProperties(
                new DebeziumTopicProperties.Topics(FILES, FILE_HIST, FOLDER));
        FileChangeUserResolver resolver = new FileChangeUserResolver(properties, fileRepository);
        consumer = new FileChangeCdcConsumer(new ObjectMapper(), resolver, userFileStatService);
    }

    @Test
    @DisplayName("FILES insert 이벤트면 after.USER_ID 사용자의 통계를 갱신한다")
    void filesInsert() {
        consumer.consume(record(FILES, """
                {"before":null,"after":{"ID":"10","USER_ID":"1","FILE_STATUS":"ACTIVE"},"op":"c"}
                """));

        then(userFileStatService).should().refresh(1L);
    }

    @Test
    @DisplayName("FILES update 로 소유자가 바뀌면 이전/이후 사용자 모두 갱신한다")
    void filesOwnerChanged() {
        consumer.consume(record(FILES, """
                {"before":{"ID":"10","USER_ID":"1","FILE_STATUS":"ACTIVE"},
                 "after":{"ID":"10","USER_ID":"2","FILE_STATUS":"ACTIVE"},"op":"u"}
                """));

        then(userFileStatService).should().refresh(1L);
        then(userFileStatService).should().refresh(2L);
    }

    @Test
    @DisplayName("FILES delete 이벤트면 before.USER_ID 사용자의 통계를 갱신한다")
    void filesDelete() {
        consumer.consume(record(FILES, """
                {"before":{"ID":"10","USER_ID":3,"FILE_STATUS":"TRASHED"},"after":null,"op":"d"}
                """));

        then(userFileStatService).should().refresh(3L);
    }

    @Test
    @DisplayName("FILE_HIST 이벤트면 FILE_ID 로 소유자를 찾아 통계를 갱신한다")
    void fileHistInsert() {
        given(fileRepository.findUserIdById(10L)).willReturn(Optional.of(1L));

        consumer.consume(record(FILE_HIST, """
                {"before":null,"after":{"ID":"5","FILE_ID":"10","FILE_SIZE":"1024"},"op":"c"}
                """));

        then(userFileStatService).should().refresh(1L);
    }

    @Test
    @DisplayName("FILE_HIST 의 파일을 찾을 수 없으면 갱신하지 않는다")
    void fileHistOrphan() {
        given(fileRepository.findUserIdById(10L)).willReturn(Optional.empty());

        consumer.consume(record(FILE_HIST, """
                {"before":null,"after":{"ID":"5","FILE_ID":"10","FILE_SIZE":"1024"},"op":"c"}
                """));

        then(userFileStatService).should(never()).refresh(any());
    }

    @Test
    @DisplayName("FOLDER 이벤트와 tombstone 은 통계를 갱신하지 않는다")
    void ignored() {
        consumer.consume(record(FOLDER, """
                {"before":null,"after":{"ID":"1","USER_ID":"1","FOLDER_NAME":"a"},"op":"c"}
                """));
        consumer.consume(record(FILES, null));

        then(userFileStatService).should(never()).refresh(any());
    }

    private static ConsumerRecord<String, String> record(String topic, String value) {
        return new ConsumerRecord<>(topic, 0, 0L, "key", value);
    }
}
