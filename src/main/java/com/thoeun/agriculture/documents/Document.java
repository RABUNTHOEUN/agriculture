package com.thoeun.agriculture.documents;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.thoeun.agriculture.crud.ApiResource;
import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.TenantId;

import java.time.Instant;

/**
 * An uploaded file (certificate, invoice scan, contract, photo), optionally attached to a record
 * by resource key and ID. The bytes stay out of JSON and are fetched through /download.
 */
@Entity
@Table(name = "document", indexes = @Index(name = "idx_document_record", columnList = "resource_type, entity_id"))
@ApiResource("documents")
@Getter
@Setter
@NoArgsConstructor
public class Document {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long documentId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, length = 255)
    private String fileName;

    @Column(nullable = false, length = 100)
    private String contentType;

    private long sizeBytes;

    // Permission catalog key and record ID it belongs to, e.g. "certifications" / 12; empty = general
    @Column(name = "resource_type", length = 40)
    private String resource;

    @Column(name = "entity_id")
    private Long entityId;

    @Column(length = 100)
    private String uploadedBy;

    private Instant uploadedAt;

    @Lob
    @Basic(fetch = FetchType.LAZY)
    @JsonIgnore
    @Column(nullable = false, columnDefinition = "LONGBLOB")
    private byte[] data;
}
