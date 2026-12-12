package com.toyproject.filestatrefactor.stat.application;

import com.toyproject.filestatrefactor.stat.domain.FileStatDelta;
import com.toyproject.filestatrefactor.stat.domain.UserStatDelta;
import com.toyproject.filestatrefactor.stat.infrastructure.persistence.FileStatDeltaRepository;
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
public class FileStatDeltaService {

    private final FileStatDeltaRepository fileStatDeltaRepository;
    private final Clock clock;

    /**
     * CDC 이벤트 한 건에서 나온 delta 들을 기록한다.
     *
     * <p>이미 기록된 {@code (eventKey, userId)} 는 건너뛴다(중복 이벤트 방지).
     * 동시에 같은 행을 넣는 경합이 생기면 유니크 제약 위반으로 트랜잭션이 실패하고,
     * Kafka 재시도 시 위의 존재 확인에서 걸러진다.</p>
     */
    @Transactional
    public void record(String eventKey, List<UserStatDelta> deltas) {
        LocalDateTime now = LocalDateTime.now(clock);
        for (UserStatDelta delta : deltas) {
            if (fileStatDeltaRepository.existsByEventKeyAndUserId(eventKey, delta.userId())) {
                log.info("Duplicate stat delta skipped. eventKey={}, userId={}", eventKey, delta.userId());
                continue;
            }
            fileStatDeltaRepository.save(FileStatDelta.create(eventKey, delta, now));
            log.info("Stat delta recorded. eventKey={}, userId={}, delta={}", eventKey, delta.userId(), delta.delta());
        }
    }
}
