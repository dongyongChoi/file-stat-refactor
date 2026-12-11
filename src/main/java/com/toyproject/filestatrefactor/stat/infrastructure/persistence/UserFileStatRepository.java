package com.toyproject.filestatrefactor.stat.infrastructure.persistence;

import com.toyproject.filestatrefactor.stat.domain.UserFileStat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserFileStatRepository extends JpaRepository<UserFileStat, Long> {

    Optional<UserFileStat> findByUserId(Long userId);

    /**
     * 사용자의 파일을 상태별로 집계한다. 파일 크기는 FILE_HIST 중 파일별 최신 이력(가장 큰 ID)을 사용한다.
     * DELETED 상태는 통계에서 제외한다.
     */
    @Query(value = """
            select f.file_status as fileStatus,
                   count(*) as fileCount,
                   coalesce(sum(h.file_size), 0) as fileSize
              from files f
              left join (
                    select file_id,
                           file_size,
                           row_number() over (partition by file_id order by id desc) as rn
                      from file_hist
                   ) h
                on h.file_id = f.id
               and h.rn = 1
             where f.user_id = :userId
               and f.file_status in ('ACTIVE', 'TRASHED')
             group by f.file_status
            """, nativeQuery = true)
    List<FileStatusAggregate> aggregateByUserId(@Param("userId") Long userId);

    interface FileStatusAggregate {
        String getFileStatus();

        Long getFileCount();

        Long getFileSize();
    }
}
