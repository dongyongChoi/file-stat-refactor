package com.toyproject.filestatrefactor.stat.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 사용자별 파일 통계 스냅샷.
 *
 * <p>CDC 이벤트의 변경분(delta)을 누적하지 않고, 이벤트를 받을 때마다 원장(FILES, FILE_HIST)에서
 * 해당 사용자의 통계를 다시 집계해 덮어쓴다. 같은 이벤트가 중복으로 오거나 토픽 간 순서가 뒤바뀌어도
 * 결과가 항상 "현재 원장 상태"와 같아지므로 멱등하다.</p>
 *
 * <p>{@code user_id} 유니크 제약으로 사용자당 한 행만 존재하도록 보장한다.</p>
 */
@Entity
@Table(
        name = "user_file_stat",
        uniqueConstraints = @UniqueConstraint(name = "uk_user_file_stat_user_id", columnNames = "user_id")
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserFileStat {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "active_file_count", nullable = false)
    private long activeFileCount;

    @Column(name = "active_file_size", nullable = false)
    private long activeFileSize;

    @Column(name = "trashed_file_count", nullable = false)
    private long trashedFileCount;

    @Column(name = "trashed_file_size", nullable = false)
    private long trashedFileSize;

    @Column(name = "refreshed_at", nullable = false)
    private LocalDateTime refreshedAt;

    public static UserFileStat empty(Long userId) {
        UserFileStat stat = new UserFileStat();
        stat.userId = userId;
        stat.refreshedAt = LocalDateTime.now();
        return stat;
    }

    public void refresh(FileStatSummary summary, LocalDateTime refreshedAt) {
        this.activeFileCount = summary.activeFileCount();
        this.activeFileSize = summary.activeFileSize();
        this.trashedFileCount = summary.trashedFileCount();
        this.trashedFileSize = summary.trashedFileSize();
        this.refreshedAt = refreshedAt;
    }
}
