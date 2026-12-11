package com.toyproject.filestatrefactor.stat.application.response;

import com.toyproject.filestatrefactor.stat.domain.UserFileStat;

import java.time.LocalDateTime;

/**
 * 대시보드 통계 조회 응답. 아직 한 번도 집계되지 않았다면 {@code generated=false}, 값은 0 이다.
 */
public record UserFileStatResponse(
        Long userId,
        boolean generated,
        long activeFileCount,
        long activeFileSize,
        long trashedFileCount,
        long trashedFileSize,
        LocalDateTime refreshedAt
) {
    public static UserFileStatResponse from(UserFileStat stat) {
        return new UserFileStatResponse(
                stat.getUserId(),
                true,
                stat.getActiveFileCount(),
                stat.getActiveFileSize(),
                stat.getTrashedFileCount(),
                stat.getTrashedFileSize(),
                stat.getRefreshedAt()
        );
    }

    public static UserFileStatResponse notGenerated(Long userId) {
        return new UserFileStatResponse(userId, false, 0, 0, 0, 0, null);
    }
}
