package com.eddie.ocr.infrastructure.persistence;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OcrJobResultRepository extends JpaRepository<OcrJobResultEntity, Long> {

    Optional<OcrJobResultEntity> findByJobId(String jobId);
}
