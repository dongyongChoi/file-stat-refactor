package com.toyproject.filestatrefactor.stat.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 파일 상태 변경 한 건이 사용자 통계에 주는 증감값 기록. (기존 MyBatis interceptor 가 남기던 변경 전후 기록의 대체)
 *
 * <ul>
 *   <li>{@code (event_key, user_id)} 유니크: 같은 CDC 이벤트가 다시 와도 delta 는 한 번만 기록된다.
 *       소유자가 바뀐 이벤트는 사용자별로 두 행이 생기므로 user_id 를 함께 묶는다.</li>
 *   <li>{@code delta_date}: CDC 이벤트 시각이 아니라 <b>이 행을 저장한 날짜</b>다. 컨슈머가 밀려
 *       전날 변경을 배치 이후에 기록하더라도, 저장일 기준이면 다음 배치에 포함되어 누락되지 않는다.</li>
 * </ul>
 */
@Entity
@Table(
        name = "file_stat_delta",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_file_stat_delta_event_user",
                columnNames = {"event_key", "user_id"}),
        indexes = @Index(name = "ix_file_stat_delta_user_date", columnList = "user_id, delta_date")
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FileStatDelta {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    private Long id;

    @Column(name = "event_key", nullable = false, length = 300)
    private String eventKey;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "active_count_delta", nullable = false)
    private long activeCountDelta;

    @Column(name = "active_size_delta", nullable = false)
    private long activeSizeDelta;

    @Column(name = "trashed_count_delta", nullable = false)
    private long trashedCountDelta;

    @Column(name = "trashed_size_delta", nullable = false)
    private long trashedSizeDelta;

    @Column(name = "delta_date", nullable = false)
    private LocalDate deltaDate;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public static FileStatDelta create(String eventKey, UserStatDelta userStatDelta, LocalDateTime now) {
        FileStatDelta row = new FileStatDelta();
        row.eventKey = eventKey;
        row.userId = userStatDelta.userId();
        StatDelta delta = userStatDelta.delta();
        row.activeCountDelta = delta.activeFileCount();
        row.activeSizeDelta = delta.activeFileSize();
        row.trashedCountDelta = delta.trashedFileCount();
        row.trashedSizeDelta = delta.trashedFileSize();
        row.deltaDate = now.toLocalDate();
        row.createdAt = now;
        return row;
    }
}
