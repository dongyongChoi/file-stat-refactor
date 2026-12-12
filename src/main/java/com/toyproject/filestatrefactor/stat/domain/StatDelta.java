package com.toyproject.filestatrefactor.stat.domain;

import com.toyproject.filestatrefactor.file.domain.FileStatus;

/**
 * 통계 4개 지표의 증감값.
 *
 * <p>파일 하나가 통계에 기여하는 값(contribution)은 상태로 정해진다.
 * 변경 전후 기여분의 차이가 곧 그 변경의 delta 다.</p>
 *
 * <pre>
 * ACTIVE  → (1, size, 0, 0)
 * TRASHED → (0, 0, 1, size)
 * DELETED / 행 없음 → (0, 0, 0, 0)
 * </pre>
 */
public record StatDelta(
        long activeFileCount,
        long activeFileSize,
        long trashedFileCount,
        long trashedFileSize
) {
    public static final StatDelta ZERO = new StatDelta(0, 0, 0, 0);

    public static StatDelta contributionOf(FileStatus status, long fileSize) {
        if (status == null) {
            return ZERO;
        }
        return switch (status) {
            case ACTIVE -> new StatDelta(1, fileSize, 0, 0);
            case TRASHED -> new StatDelta(0, 0, 1, fileSize);
            case DELETED -> ZERO;
        };
    }

    /**
     * 상태가 통계에 기여하는지. 기여하지 않으면 파일 크기를 알 필요가 없다.
     */
    public static boolean contributes(FileStatus status) {
        return status == FileStatus.ACTIVE || status == FileStatus.TRASHED;
    }

    public StatDelta minus(StatDelta other) {
        return new StatDelta(
                activeFileCount - other.activeFileCount,
                activeFileSize - other.activeFileSize,
                trashedFileCount - other.trashedFileCount,
                trashedFileSize - other.trashedFileSize
        );
    }

    public StatDelta negate() {
        return ZERO.minus(this);
    }

    public boolean isZero() {
        return this.equals(ZERO);
    }
}
