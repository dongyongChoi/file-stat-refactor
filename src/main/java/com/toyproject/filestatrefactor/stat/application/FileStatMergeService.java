package com.toyproject.filestatrefactor.stat.application;

import com.toyproject.filestatrefactor.stat.infrastructure.persistence.UserFileStatRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileStatMergeService {

    private final UserFileStatRepository userFileStatRepository;
    private final Clock clock;

    /**
     * 전날까지의 delta 를 기준 통계에 합친다. 새벽 배치가 호출한다.
     */
    @Transactional
    public int mergeUntilYesterday() {
        return mergeUntil(LocalDate.now(clock).minusDays(1));
    }

    /**
     * {@code until} 까지의 delta 를 기준 통계에 합친다.
     *
     * <p>오늘 이후 날짜는 허용하지 않는다. 오늘 delta 는 아직 계속 쌓이는 중이라,
     * 오늘을 경계로 MERGE 하면 그 뒤에 들어온 오늘 delta 가 {@code merged_until} 이하로 취급되어 영영 빠진다.</p>
     */
    @Transactional
    public int mergeUntil(LocalDate until) {
        LocalDate today = LocalDate.now(clock);
        if (!until.isBefore(today)) {
            throw new IllegalArgumentException("오늘(" + today + ") 이전 날짜까지만 MERGE 할 수 있습니다. until=" + until);
        }
        int mergedUsers = userFileStatRepository.mergeDeltasUntil(until, LocalDateTime.now(clock));
        log.info("File stat delta merged. until={}, mergedUsers={}", until, mergedUsers);
        return mergedUsers;
    }
}
