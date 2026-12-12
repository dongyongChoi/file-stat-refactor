package com.toyproject.filestatrefactor.file.infrastructure.persistence;

import com.toyproject.filestatrefactor.file.domain.FileHist;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface FileHistRepository extends JpaRepository<FileHist, Long> {

    /**
     * 파일의 이력 중 하나를 조회한다. file_size 는 바뀌지 않으므로 어느 이력이든 크기는 같다.
     */
    Optional<FileHist> findFirstByFile_IdOrderByIdAsc(Long fileId);
}
