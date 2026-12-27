package com.aegismy.repository;

import com.aegismy.model.IncidentRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface IncidentRecordRepository extends JpaRepository<IncidentRecord, Long> {

    List<IncidentRecord> findByUserIdOrderByIncidentDateDescCreatedAtDesc(Long userId);

    Optional<IncidentRecord> findByIdAndUserId(Long id, Long userId);
}