package com.thoeun.agriculture.analytics;

import com.thoeun.agriculture.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Read-only (analytics:read): figures, insights and the optional AI summary. */
@RestController
@RequestMapping("${api.prefix}/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsService analytics;
    private final AiSummaryService ai;

    @GetMapping
    public ResponseEntity<ApiResponse> overview() {
        return ResponseEntity.ok(new ApiResponse("Analytics", analytics.overview()));
    }

    /** Whether AI summaries are set up, without generating one. */
    @GetMapping("/ai-status")
    public ResponseEntity<ApiResponse> aiStatus() {
        return ResponseEntity.ok(new ApiResponse("AI status", new AiSummaryService.AiSummary(ai.configured(), null, null)));
    }

    @GetMapping("/ai-summary")
    public ResponseEntity<ApiResponse> aiSummary(@RequestParam(defaultValue = "en") String lang,
                                                 @RequestParam(defaultValue = "false") boolean refresh) {
        return ResponseEntity.ok(new ApiResponse("AI summary", ai.summary(lang, refresh)));
    }
}
