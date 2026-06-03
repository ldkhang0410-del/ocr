package com.eddie.ocr.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentFileRepository extends JpaRepository<DocumentFileEntity, Long> {

    List<DocumentFileEntity> findByJobIdOrderByCreatedAtAsc(String jobId);

    Optional<DocumentFileEntity> findFirstByJobIdAndRoleOrderByCreatedAtAsc(
            String jobId,
            com.eddie.ocr.domain.DocumentFileRole role
    );
}
