package com.toyproject.filestatrefactor.stat.application;

import com.toyproject.filestatrefactor.file.domain.FileStatus;
import com.toyproject.filestatrefactor.stat.application.response.UserFileStatResponse;
import com.toyproject.filestatrefactor.stat.domain.FileStatSummary;
import com.toyproject.filestatrefactor.stat.domain.UserFileStat;
import com.toyproject.filestatrefactor.stat.infrastructure.persistence.UserFileStatRepository;
import com.toyproject.filestatrefactor.stat.infrastructure.persistence.UserFileStatRepository.FileStatusAggregate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserFileStatService {

    private final UserFileStatRepository userFileStatRepository;
    private final Clock clock;

    /**
     * 원장에서 사용자 통계를 다시 집계해 저장한다. 몇 번을 호출해도 결과는 같다(멱등).
     *
     * <p>동시에 같은 사용자의 첫 통계 행을 만들려고 하면 {@code user_id} 유니크 제약 위반이 날 수 있다.
     * 이 경우 예외를 던져 Kafka 에러 핸들러가 재시도하게 하고, 재시도 시에는 기존 행을 찾아 갱신한다.</p>
     */
    @Transactional
    public void refresh(Long userId) {
        FileStatSummary summary = summarize(userFileStatRepository.aggregateByUserId(userId));

        UserFileStat stat = userFileStatRepository.findByUserId(userId)
                .orElseGet(() -> UserFileStat.empty(userId));
        stat.refresh(summary, LocalDateTime.now(clock));
        userFileStatRepository.save(stat);

        log.info("User file stat refreshed. userId={}, summary={}", userId, summary);
    }

    public UserFileStatResponse get(Long userId) {
        return userFileStatRepository.findByUserId(userId)
                .map(UserFileStatResponse::from)
                .orElseGet(() -> UserFileStatResponse.notGenerated(userId));
    }

    private FileStatSummary summarize(List<FileStatusAggregate> aggregates) {
        long activeCount = 0, activeSize = 0, trashedCount = 0, trashedSize = 0;
        for (FileStatusAggregate aggregate : aggregates) {
            FileStatus status = FileStatus.valueOf(aggregate.getFileStatus());
            long count = nullToZero(aggregate.getFileCount());
            long size = nullToZero(aggregate.getFileSize());
            switch (status) {
                case ACTIVE -> {
                    activeCount = count;
                    activeSize = size;
                }
                case TRASHED -> {
                    trashedCount = count;
                    trashedSize = size;
                }
                case DELETED -> {
                    // 집계 쿼리에서 제외되므로 도달하지 않는다.
                }
            }
        }
        return new FileStatSummary(activeCount, activeSize, trashedCount, trashedSize);
    }

    private static long nullToZero(Long value) {
        return value == null ? 0L : value;
    }
}
