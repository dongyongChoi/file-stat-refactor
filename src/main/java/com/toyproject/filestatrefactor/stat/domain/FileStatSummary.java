package com.toyproject.filestatrefactor.stat.domain;

/**
 * 원장에서 집계한 사용자 파일 통계 값.
 */
public record FileStatSummary(
        long activeFileCount,
        long activeFileSize,
        long trashedFileCount,
        long trashedFileSize
) {
}
