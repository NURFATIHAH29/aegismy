package com.aegismy.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "evidence_items")
public class EvidenceItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "incident_id", nullable = false)
    private IncidentRecord incident;

    // FILE, LINK, atau NOTE
    @Column(nullable = false)
    private String itemType;

    // Nama fail asal untuk paparan (jika FILE)
    private String originalFilename;

    // Nama fail UUID rawak yang disimpan dalam disk (jika FILE)
    private String storedFilename;

    // MIME type yang disahkan daripada kandungan fail
    private String contentType;

    // URL atau teks nota (jika LINK / NOTE)
    @Column(columnDefinition = "TEXT")
    private String contentValue;

    @Column(nullable = false)
    private LocalDate evidenceDate;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    // Token sementara untuk akses 15 minit (FR-EVD-07)
    private String tempToken;
    private LocalDateTime tokenExpiresAt;

    private LocalDateTime createdAt = LocalDateTime.now();

    public EvidenceItem() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public IncidentRecord getIncident() {
        return incident;
    }

    public void setIncident(IncidentRecord incident) {
        this.incident = incident;
    }

    public String getItemType() {
        return itemType;
    }

    public void setItemType(String itemType) {
        this.itemType = itemType;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public void setOriginalFilename(String originalFilename) {
        this.originalFilename = originalFilename;
    }

    public String getStoredFilename() {
        return storedFilename;
    }

    public void setStoredFilename(String storedFilename) {
        this.storedFilename = storedFilename;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public String getContentValue() {
        return contentValue;
    }

    public void setContentValue(String contentValue) {
        this.contentValue = contentValue;
    }

    public LocalDate getEvidenceDate() {
        return evidenceDate;
    }

    public void setEvidenceDate(LocalDate evidenceDate) {
        this.evidenceDate = evidenceDate;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getTempToken() {
        return tempToken;
    }

    public void setTempToken(String tempToken) {
        this.tempToken = tempToken;
    }

    public LocalDateTime getTokenExpiresAt() {
        return tokenExpiresAt;
    }

    public void setTokenExpiresAt(LocalDateTime tokenExpiresAt) {
        this.tokenExpiresAt = tokenExpiresAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}