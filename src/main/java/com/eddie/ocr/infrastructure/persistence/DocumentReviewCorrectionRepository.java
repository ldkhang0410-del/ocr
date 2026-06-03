package com.eddie.ocr.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface DocumentReviewCorrectionRepository extends JpaRepository<DocumentReviewCorrectionEntity, Long> {

    List<DocumentReviewCorrectionEntity> findByJobId(String jobId);

    Optional<DocumentReviewCorrectionEntity> findFirstByJobIdAndFieldNameOrderByCreatedAtDesc(
            String jobId, String fieldName);
}
