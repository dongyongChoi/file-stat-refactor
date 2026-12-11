package com.toyproject.filestatrefactor.file.infrastructure.persistence;

import com.toyproject.filestatrefactor.file.domain.File;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface FileRepository extends JpaRepository<File, Long> {

    @Query("select f.user.id from File f where f.id = :fileId")
    Optional<Long> findUserIdById(@Param("fileId") Long fileId);
}
