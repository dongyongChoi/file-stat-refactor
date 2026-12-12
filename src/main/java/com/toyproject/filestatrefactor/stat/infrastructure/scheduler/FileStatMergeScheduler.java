package com.toyproject.filestatrefactor.stat.infrastructure.scheduler;

import com.toyproject.filestatrefactor.stat.application.FileStatMergeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 새벽에 전날까지의 delta 를 기준 통계에 합친다.
 *
 * <p>자정 직후가 아니라 새벽에 도는 이유: 자정 직전에 저장되고 자정 직후 커밋된 delta 도
 * 배치 시점에는 커밋이 끝나 있도록 여유를 둔다.</p>
 *
 * <p>서버가 여러 대면 각 서버에서 동시에 돌 수 있다. MERGE 대상이 {@code merged_until} 이후 delta 로
 * 한정되므로 두 번째 실행은 반영할 것이 없지만, 다중 서버 운영 시에는 ShedLock 같은 분산 락을 검토한다.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FileStatMergeScheduler {

    private final FileStatMergeService fileStatMergeService;

    @Scheduled(cron = "${app.stat.merge-cron}", zone = "${app.stat.zone}")
    public void mergeDaily() {
        try {
            fileStatMergeService.mergeUntilYesterday();
        } catch (Exception e) {
            // 실패해도 조회는 merged_until 이후 delta 를 더하므로 값은 맞다. 다음 실행에서 이어서 반영한다.
            log.error("Daily file stat merge failed.", e);
        }
    }
}
