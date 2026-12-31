package com.thoeun.agriculture.documents;

import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.exceptions.ResourceNotFoundException;
import com.thoeun.agriculture.response.ApiResponse;
import com.thoeun.agriculture.security.PermissionCatalog;
import com.thoeun.agriculture.security.UserDetailsImpl;
import com.thoeun.agriculture.tenancy.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Set;

import static org.springframework.http.HttpStatus.CREATED;

/** Upload, list, download and delete documents (documents:create/read/delete). */
@RestController
@RequestMapping("${api.prefix}/documents")
@RequiredArgsConstructor
public class DocumentController {

    private static final long MAX_BYTES = 10L * 1024 * 1024;
    // Shown inline when opened; anything else downloads
    private static final Set<String> INLINE = Set.of("application/pdf", "image/png", "image/jpeg", "image/webp", "image/gif", "text/plain");

    private final DocumentRepository documents;
    private final Clock clock;

    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse> list(@RequestParam(required = false) String resource, @RequestParam(required = false) Long entityId) {
        List<Document> found = resource != null && entityId != null
                ? documents.findByResourceAndEntityIdOrderByUploadedAtDesc(resource, entityId)
                : documents.findAllByOrderByUploadedAtDesc();
        return ResponseEntity.ok(new ApiResponse("Success", found));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public ResponseEntity<ApiResponse> upload(@RequestPart("file") MultipartFile file,
                                              @RequestParam(required = false) String title,
                                              @RequestParam(required = false) String resource,
                                              @RequestParam(required = false) Long entityId,
                                              @AuthenticationPrincipal UserDetailsImpl user) throws IOException {
        if (TenantContext.isRoot()) {
            throw new BadRequestException("Select an organization first");
        }
        if (file.isEmpty()) {
            throw new BadRequestException("Choose a file to upload");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new BadRequestException("Files can be at most 10 MB");
        }
        if (resource != null && !resource.isBlank() && !PermissionCatalog.isResource(resource)) {
            throw new BadRequestException("Unknown record type");
        }
        String fileName = file.getOriginalFilename() == null || file.getOriginalFilename().isBlank() ? "file" : file.getOriginalFilename();
        Document document = new Document();
        document.setTitle(truncate(title == null || title.isBlank() ? fileName : title.trim(), 150));
        document.setFileName(truncate(fileName, 255));
        document.setContentType(truncate(file.getContentType() == null ? MediaType.APPLICATION_OCTET_STREAM_VALUE : file.getContentType(), 100));
        document.setSizeBytes(file.getSize());
        document.setResource(resource == null || resource.isBlank() ? null : resource);
        document.setEntityId(document.getResource() == null ? null : entityId);
        document.setUploadedBy(user.getUsername());
        document.setUploadedAt(clock.instant());
        document.setData(file.getBytes());
        return ResponseEntity.status(CREATED).body(new ApiResponse("Document uploaded", documents.save(document)));
    }

    @GetMapping("/{id}/download")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> download(@PathVariable Long id) {
        Document document = documents.findById(id).orElseThrow(() -> new ResourceNotFoundException("Document not found"));
        boolean inline = INLINE.contains(document.getContentType());
        ContentDisposition disposition = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(document.getFileName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .contentType(inline ? MediaType.parseMediaType(document.getContentType()) : MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                // Uploaded files are never sniffed or run as a page
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "sandbox")
                .body(document.getData());
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<ApiResponse> delete(@PathVariable Long id) {
        Document document = documents.findById(id).orElseThrow(() -> new ResourceNotFoundException("Document not found"));
        documents.delete(document);
        return ResponseEntity.ok(new ApiResponse("Document deleted", null));
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
