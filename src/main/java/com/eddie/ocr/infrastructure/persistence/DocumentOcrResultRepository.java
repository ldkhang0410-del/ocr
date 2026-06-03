package com.eddie.ocr.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentOcrResultRepository extends JpaRepository<DocumentOcrResultEntity, Long> {

    List<DocumentOcrResultEntity> findByJobIdOrderByCreatedAtAsc(String jobId);

    Optional<DocumentOcrResultEntity> findTopByJobIdOrderByCreatedAtDesc(String jobId);
}
