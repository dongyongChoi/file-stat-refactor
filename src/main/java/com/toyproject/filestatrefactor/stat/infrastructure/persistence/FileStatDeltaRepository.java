package com.toyproject.filestatrefactor.stat.infrastructure.persistence;

import com.toyproject.filestatrefactor.stat.domain.FileStatDelta;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FileStatDeltaRepository extends JpaRepository<FileStatDelta, Long> {

    boolean existsByEventKeyAndUserId(String eventKey, Long userId);
}
