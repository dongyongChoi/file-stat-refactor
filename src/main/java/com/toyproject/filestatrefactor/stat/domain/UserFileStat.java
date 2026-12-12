package com.toyproject.filestatrefactor.stat.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 사용자별 기준 통계. 새벽 배치만 갱신한다.
 *
 * <p>{@code merged_until} 은 "이 날짜까지의 delta 가 반영되어 있다"는 표시다.
 * 실시간 조회는 기준 통계에 {@code delta_date > merged_until} 인 delta 를 더한다.
 * 배치가 늦거나 실패해도 조회 값이 틀어지지 않고, 배치를 다시 돌려도 이미 반영된 delta 는 다시 더하지 않는다.</p>
 *
 * <p>실제 갱신은 {@code UserFileStatRepository#mergeDeltasUntil} 의 Oracle MERGE 한 문장으로 수행하며,
 * 이 엔티티는 테이블 정의 역할을 한다.</p>
 */
@Entity
@Table(name = "user_file_stat")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserFileStat {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "active_file_count", nullable = false)
    private long activeFileCount;

    @Column(name = "active_file_size", nullable = false)
    private long activeFileSize;

    @Column(name = "trashed_file_count", nullable = false)
    private long trashedFileCount;

    @Column(name = "trashed_file_size", nullable = false)
    private long trashedFileSize;

    @Column(name = "merged_until", nullable = false)
    private LocalDate mergedUntil;

    @Column(name = "merged_at", nullable = false)
    private LocalDateTime mergedAt;
}
