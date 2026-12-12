package com.toyproject.filestatrefactor.stat.infrastructure.persistence;

import com.toyproject.filestatrefactor.stat.domain.UserFileStat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;

public interface UserFileStatRepository extends JpaRepository<UserFileStat, Long> {

    /**
     * {@code until} 까지의 미반영 delta 를 사용자별로 합산해 기준 통계에 MERGE 하고 {@code merged_until} 을 옮긴다.
     *
     * <p>사용자별 "미반영" 범위는 {@code merged_until < delta_date <= until} 이다.
     * 한 문장이라 원자적이며, 같은 {@code until} 로 다시 실행하면 대상 delta 가 없어 아무것도 바뀌지 않는다.
     * {@code merged_until} 이 이미 {@code until} 이상인 사용자는 대상이 없으므로 뒤로 돌아가지 않는다.</p>
     *
     * @return MERGE 된 사용자 수
     */
    @Modifying
    @Query(value = """
            merge into user_file_stat s
            using (
                select d.user_id,
                       sum(d.active_count_delta)  as active_count_delta,
                       sum(d.active_size_delta)   as active_size_delta,
                       sum(d.trashed_count_delta) as trashed_count_delta,
                       sum(d.trashed_size_delta)  as trashed_size_delta
                  from file_stat_delta d
                  left join user_file_stat cur
                    on cur.user_id = d.user_id
                 where d.delta_date <= :until
                   and (cur.merged_until is null or d.delta_date > cur.merged_until)
                 group by d.user_id
            ) x
            on (s.user_id = x.user_id)
            when matched then update set
                s.active_file_count  = s.active_file_count  + x.active_count_delta,
                s.active_file_size   = s.active_file_size   + x.active_size_delta,
                s.trashed_file_count = s.trashed_file_count + x.trashed_count_delta,
                s.trashed_file_size  = s.trashed_file_size  + x.trashed_size_delta,
                s.merged_until       = :until,
                s.merged_at          = :mergedAt
            when not matched then insert
                (user_id, active_file_count, active_file_size, trashed_file_count, trashed_file_size,
                 merged_until, merged_at)
            values
                (x.user_id, x.active_count_delta, x.active_size_delta, x.trashed_count_delta, x.trashed_size_delta,
                 :until, :mergedAt)
            """, nativeQuery = true)
    int mergeDeltasUntil(@Param("until") LocalDate until, @Param("mergedAt") LocalDateTime mergedAt);

    /**
     * 실시간 통계 = 기준 통계 + {@code merged_until} 이후 delta 합계.
     *
     * <p>기준 통계와 delta 를 <b>한 SQL 문장</b>으로 읽는다. Oracle 은 문장 단위로 읽기 일관성을 보장하므로
     * 조회 도중 배치 MERGE 가 커밋되어도 같은 delta 를 두 번 세거나 빠뜨리지 않는다.</p>
     */
    @Query(value = """
            select coalesce(max(s.active_file_count), 0)  + coalesce(sum(d.active_count_delta), 0)  as activeFileCount,
                   coalesce(max(s.active_file_size), 0)   + coalesce(sum(d.active_size_delta), 0)   as activeFileSize,
                   coalesce(max(s.trashed_file_count), 0) + coalesce(sum(d.trashed_count_delta), 0) as trashedFileCount,
                   coalesce(max(s.trashed_file_size), 0)  + coalesce(sum(d.trashed_size_delta), 0)  as trashedFileSize,
                   to_char(max(s.merged_until), 'YYYY-MM-DD') as mergedUntil,
                   count(d.id) as pendingDeltaCount
              from (select :userId as user_id from dual) u
              left join user_file_stat s
                on s.user_id = u.user_id
              left join file_stat_delta d
                on d.user_id = u.user_id
               and (s.merged_until is null or d.delta_date > s.merged_until)
            """, nativeQuery = true)
    RealtimeStat findRealtimeStat(@Param("userId") Long userId);

    interface RealtimeStat {
        Long getActiveFileCount();

        Long getActiveFileSize();

        Long getTrashedFileCount();

        Long getTrashedFileSize();

        /**
         * yyyy-MM-dd. 한 번도 MERGE 되지 않았으면 null.
         */
        String getMergedUntil();

        Long getPendingDeltaCount();
    }
}
