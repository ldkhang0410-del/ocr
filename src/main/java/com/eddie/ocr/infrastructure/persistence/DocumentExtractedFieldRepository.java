package com.eddie.ocr.infrastructure.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentExtractedFieldRepository extends JpaRepository<DocumentExtractedFieldEntity, Long> {

    List<DocumentExtractedFieldEntity> findByJobIdOrderByFieldNameAsc(String jobId);

    void deleteByJobId(String jobId);
}
