package com.toyproject.filestatrefactor.file.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.toyproject.filestatrefactor.file.domain.FileHist;
import com.toyproject.filestatrefactor.file.infrastructure.persistence.FileHistRepository;
import com.toyproject.filestatrefactor.stat.domain.StatDelta;
import com.toyproject.filestatrefactor.stat.domain.UserStatDelta;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class FileStatDeltaExtractorTest {

    static final long FILE_ID = 10L;
    static final long SIZE = 1000L;

    @Mock
    FileHistRepository fileHistRepository;

    FileStatDeltaExtractor extractor;
    ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        extractor = new FileStatDeltaExtractor(fileHistRepository);
    }

    @Test
    @DisplayName("업로드(insert ACTIVE): active +1, +size")
    void upload() {
        givenSize(SIZE);

        assertThat(extractor.extract(event(null, row(1, "ACTIVE"), "c")))
                .containsExactly(new UserStatDelta(1L, new StatDelta(1, SIZE, 0, 0)));
    }

    @Test
    @DisplayName("스냅샷(op=r)도 insert 와 같이 처리한다")
    void snapshotRead() {
        givenSize(SIZE);

        assertThat(extractor.extract(event(null, row(1, "TRASHED"), "r")))
                .containsExactly(new UserStatDelta(1L, new StatDelta(0, 0, 1, SIZE)));
    }

    @Test
    @DisplayName("휴지통 이동(ACTIVE→TRASHED): active -1/-size, trashed +1/+size")
    void moveToTrash() {
        givenSize(SIZE);

        assertThat(extractor.extract(event(row(1, "ACTIVE"), row(1, "TRASHED"), "u")))
                .containsExactly(new UserStatDelta(1L, new StatDelta(-1, -SIZE, 1, SIZE)));
    }

    @Test
    @DisplayName("휴지통에서 삭제(TRASHED→DELETED): trashed -1/-size")
    void deleteFromTrash() {
        givenSize(SIZE);

        assertThat(extractor.extract(event(row(1, "TRASHED"), row(1, "DELETED"), "u")))
                .containsExactly(new UserStatDelta(1L, new StatDelta(0, 0, -1, -SIZE)));
    }

    @Test
    @DisplayName("상태가 그대로인 update(이름 변경 등)는 delta 가 없다")
    void sameStatus() {
        givenSize(SIZE);

        assertThat(extractor.extract(event(row(1, "ACTIVE"), row(1, "ACTIVE"), "u"))).isEmpty();
    }

    @Test
    @DisplayName("통계에 기여하지 않는 상태끼리의 변경은 크기를 조회하지 않는다")
    void deletedOnly() {
        assertThat(extractor.extract(event(row(1, "DELETED"), row(1, "DELETED"), "u"))).isEmpty();

        then(fileHistRepository).should(never()).findFirstByFile_IdOrderByIdAsc(any());
    }

    @Test
    @DisplayName("소유자가 바뀌면 이전 사용자는 빼고 이후 사용자는 더한다")
    void ownerChanged() {
        givenSize(SIZE);

        assertThat(extractor.extract(event(row(1, "ACTIVE"), row(2, "ACTIVE"), "u")))
                .containsExactly(
                        new UserStatDelta(1L, new StatDelta(-1, -SIZE, 0, 0)),
                        new UserStatDelta(2L, new StatDelta(1, SIZE, 0, 0)));
    }

    @Test
    @DisplayName("물리 삭제(op=d): 변경 전 기여분을 뺀다")
    void physicalDelete() {
        givenSize(SIZE);

        assertThat(extractor.extract(event(row(1, "ACTIVE"), null, "d")))
                .containsExactly(new UserStatDelta(1L, new StatDelta(-1, -SIZE, 0, 0)));
    }

    @Test
    @DisplayName("파일 이력이 없으면 예외를 던져 Kafka 가 재시도하게 한다")
    void missingHistory() {
        given(fileHistRepository.findFirstByFile_IdOrderByIdAsc(FILE_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> extractor.extract(event(null, row(1, "ACTIVE"), "c")))
                .isInstanceOf(IllegalStateException.class);
    }

    private void givenSize(long size) {
        FileHist hist = new FileHist();
        hist.setFileSize(size);
        given(fileHistRepository.findFirstByFile_IdOrderByIdAsc(FILE_ID)).willReturn(Optional.of(hist));
    }

    /**
     * Debezium(decimal.handling.mode=string) 형식의 FILES 행.
     */
    private static String row(long userId, String status) {
        return """
                {"ID":"%d","USER_ID":"%d","FILE_STATUS":"%s","FILE_NAME":"a","FILE_EXT":"txt"}
                """.formatted(FILE_ID, userId, status);
    }

    private DebeziumChangeEvent event(String before, String after, String op) {
        String json = """
                {"before":%s,"after":%s,"op":"%s"}
                """.formatted(before, after, op);
        return DebeziumChangeEvent.parse(objectMapper, json).orElseThrow();
    }
}
