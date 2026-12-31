package com.thoeun.agriculture.audit;

import com.thoeun.agriculture.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/** Read-only: GET needs {@code auditLogs:read}; the log can't be edited through the API. */
@RestController
@RequestMapping("${api.prefix}/auditLogs")
@RequiredArgsConstructor
public class AuditLogController {

    private final AuditService auditService;

    @GetMapping
    public ResponseEntity<ApiResponse> search(@RequestParam(required = false) String resource,
                                              @RequestParam(required = false) Long entityId,
                                              @RequestParam(required = false) String action,
                                              @RequestParam(required = false) String actor,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                              @RequestParam(defaultValue = "200") int limit) {
        var filter = new AuditService.Filter(resource, entityId, action, actor, from, to, limit);
        return ResponseEntity.ok(new ApiResponse("Audit log", auditService.search(filter)));
    }
}
