package com.toyproject.filestatrefactor.stat.application.response;

import com.toyproject.filestatrefactor.stat.infrastructure.persistence.UserFileStatRepository.RealtimeStat;

import java.time.LocalDate;

/**
 * 대시보드 실시간 통계.
 *
 * @param mergedUntil       기준 통계에 반영된 마지막 날짜. 한 번도 MERGE 되지 않았으면 null
 * @param pendingDeltaCount 기준 통계에 아직 반영되지 않아 조회 시 합산한 delta 건수
 */
public record UserFileStatResponse(
        Long userId,
        long activeFileCount,
        long activeFileSize,
        long trashedFileCount,
        long trashedFileSize,
        LocalDate mergedUntil,
        long pendingDeltaCount
) {
    public static UserFileStatResponse of(Long userId, RealtimeStat stat) {
        return new UserFileStatResponse(
                userId,
                nullToZero(stat.getActiveFileCount()),
                nullToZero(stat.getActiveFileSize()),
                nullToZero(stat.getTrashedFileCount()),
                nullToZero(stat.getTrashedFileSize()),
                stat.getMergedUntil() == null ? null : LocalDate.parse(stat.getMergedUntil()),
                nullToZero(stat.getPendingDeltaCount())
        );
    }

    private static long nullToZero(Long value) {
        return value == null ? 0L : value;
    }
}
