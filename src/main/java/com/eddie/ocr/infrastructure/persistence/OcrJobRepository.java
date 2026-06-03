package com.eddie.ocr.infrastructure.persistence;

import com.eddie.ocr.domain.OcrJobStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OcrJobRepository extends JpaRepository<OcrJobEntity, Long> {

    Optional<OcrJobEntity> findByJobId(String jobId);

    long countByStatus(OcrJobStatus status);

    @Query(value = """
            SELECT *
            FROM ocr_jobs
            WHERE id IN (
                SELECT id
                FROM ocr_jobs
                WHERE status = 'QUEUED'
                ORDER BY created_at
                LIMIT :limit
                FOR UPDATE SKIP LOCKED
            )
            ORDER BY created_at
            """, nativeQuery = true)
    List<OcrJobEntity> findQueuedForUpdate(@Param("limit") int limit);

    @Query(value = "SELECT nextval('ocr_job_seq')", nativeQuery = true)
    long nextJobSequence();
}
