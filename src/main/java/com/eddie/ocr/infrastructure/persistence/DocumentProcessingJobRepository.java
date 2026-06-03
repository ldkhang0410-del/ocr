package com.eddie.ocr.infrastructure.persistence;

import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DocumentProcessingJobRepository extends JpaRepository<DocumentProcessingJobEntity, Long> {

    Optional<DocumentProcessingJobEntity> findByJobId(String jobId);

    long countByStatus(com.eddie.ocr.domain.DocumentJobStatus status);

    @Query(value = """
            SELECT *
            FROM document_jobs
            WHERE id IN (
                SELECT id
                FROM document_jobs
                WHERE status IN ('PENDING', 'QUEUED')
                ORDER BY priority DESC, created_at
                LIMIT :limit
                FOR UPDATE SKIP LOCKED
            )
            ORDER BY priority DESC, created_at
            """, nativeQuery = true)
    List<DocumentProcessingJobEntity> findPendingForUpdate(@Param("limit") int limit);

    @Query(value = "SELECT nextval('document_job_seq')", nativeQuery = true)
    long nextJobSequence();
}
