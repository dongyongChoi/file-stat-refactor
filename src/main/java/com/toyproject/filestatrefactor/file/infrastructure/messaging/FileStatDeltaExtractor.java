package com.toyproject.filestatrefactor.file.infrastructure.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.toyproject.filestatrefactor.file.domain.FileStatus;
import com.toyproject.filestatrefactor.file.infrastructure.persistence.FileHistRepository;
import com.toyproject.filestatrefactor.stat.domain.StatDelta;
import com.toyproject.filestatrefactor.stat.domain.UserStatDelta;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * FILES 테이블 CDC 이벤트에서 사용자별 통계 delta 를 계산한다.
 *
 * <p>delta = 변경 후 기여분 − 변경 전 기여분 ({@link StatDelta#contributionOf}).</p>
 *
 * <p>파일 크기는 FILES 에 없어 FILE_HIST 를 조회한다. 전제는 다음과 같다.</p>
 * <ul>
 *   <li>file_size 는 바뀌지 않는다. 그래서 이벤트를 늦게 처리해도 조회한 크기가 이벤트 시점의 크기와 같다.</li>
 *   <li>FILES 와 FILE_HIST 는 같은 트랜잭션에서 저장된다. CDC 는 커밋된 변경만 내보내므로
 *       FILES 이벤트를 받을 때 FILE_HIST 행은 이미 존재한다.</li>
 * </ul>
 * <p>이력이 없으면 전제가 깨진 것이므로 예외를 던져 Kafka 가 재시도하게 한다.</p>
 */
@Component
@RequiredArgsConstructor
public class FileStatDeltaExtractor {

    static final String ID = "ID";
    static final String USER_ID = "USER_ID";
    static final String FILE_STATUS = "FILE_STATUS";

    private final FileHistRepository fileHistRepository;

    public List<UserStatDelta> extract(DebeziumChangeEvent event) {
        Optional<FileRow> before = FileRow.from(event.before());
        Optional<FileRow> after = FileRow.from(event.after());
        if (before.isEmpty() && after.isEmpty()) {
            return List.of();
        }

        boolean needsSize = before.map(FileRow::contributes).orElse(false)
                || after.map(FileRow::contributes).orElse(false);
        if (!needsSize) {
            // DELETED ↔ DELETED 같은 변경은 통계에 영향이 없다.
            return List.of();
        }

        long fileId = after.or(() -> before).map(FileRow::fileId).orElseThrow();
        long fileSize = fileHistRepository.findFirstByFile_IdOrderByIdAsc(fileId)
                .map(hist -> hist.getFileSize())
                .orElseThrow(() -> new IllegalStateException(
                        "파일 이력(FILE_HIST)이 없어 크기를 알 수 없습니다. fileId=" + fileId));

        StatDelta beforeContribution = before.map(row -> row.contribution(fileSize)).orElse(StatDelta.ZERO);
        StatDelta afterContribution = after.map(row -> row.contribution(fileSize)).orElse(StatDelta.ZERO);

        Long beforeUser = before.map(FileRow::userId).orElse(null);
        Long afterUser = after.map(FileRow::userId).orElse(null);

        List<UserStatDelta> result = new ArrayList<>();
        if (beforeUser == null || afterUser == null || Objects.equals(beforeUser, afterUser)) {
            Long userId = afterUser != null ? afterUser : beforeUser;
            addIfNonZero(result, userId, afterContribution.minus(beforeContribution));
        } else {
            // 소유자가 바뀌면 이전 사용자에서 빼고 이후 사용자에 더한다.
            addIfNonZero(result, beforeUser, beforeContribution.negate());
            addIfNonZero(result, afterUser, afterContribution);
        }
        return result;
    }

    private static void addIfNonZero(List<UserStatDelta> result, Long userId, StatDelta delta) {
        if (!delta.isZero()) {
            result.add(new UserStatDelta(userId, delta));
        }
    }

    private record FileRow(long fileId, Long userId, FileStatus status) {

        static Optional<FileRow> from(JsonNode row) {
            if (row == null) {
                return Optional.empty();
            }
            long fileId = DebeziumChangeEvent.readLong(row, ID)
                    .orElseThrow(() -> new IllegalArgumentException("FILES 이벤트에 ID 가 없습니다. row=" + row));
            Long userId = DebeziumChangeEvent.readLong(row, USER_ID)
                    .orElseThrow(() -> new IllegalArgumentException("FILES 이벤트에 USER_ID 가 없습니다. row=" + row));
            FileStatus status = DebeziumChangeEvent.readText(row, FILE_STATUS)
                    .map(FileStatus::valueOf)
                    .orElse(null);
            return Optional.of(new FileRow(fileId, userId, status));
        }

        boolean contributes() {
            return StatDelta.contributes(status);
        }

        StatDelta contribution(long fileSize) {
            return StatDelta.contributionOf(status, fileSize);
        }
    }
}
