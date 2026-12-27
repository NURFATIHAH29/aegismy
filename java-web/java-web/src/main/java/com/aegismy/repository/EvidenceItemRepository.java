package com.aegismy.repository;

import com.aegismy.model.EvidenceItem;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EvidenceItemRepository extends JpaRepository<EvidenceItem, Long> {
    List<EvidenceItem> findByIncidentIdOrderByEvidenceDateAsc(Long incidentId);
    Optional<EvidenceItem> findByTempToken(String tempToken);
}