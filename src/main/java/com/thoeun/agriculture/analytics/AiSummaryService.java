package com.thoeun.agriculture.analytics;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.AnthropicException;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.tenancy.TenantContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * An optional plain-language summary of the analytics figures, written by Claude. Off unless
 * ANTHROPIC_API_KEY is set. Only aggregated figures and insight codes are sent (no names of
 * people). Results are cached per organization and language for an hour to limit cost.
 */
@Slf4j
@Service
public class AiSummaryService {

    private static final String MODEL = "claude-opus-5-5";
    private static final Duration CACHE_FOR = Duration.ofHours(1);
    private static final String SYSTEM = """
            You are an agronomist and farm business adviser. You receive a JSON snapshot of one farm \
            organization: year-to-date money, crops, stock, receivables, livestock, machinery, tasks \
            and sensor alerts, plus rule-based insight codes. Write 3 to 6 short, concrete \
            recommendations, most important first, one per line starting with "- ". Base every point \
            on the numbers given; don't invent data. If everything looks fine, say so briefly and \
            suggest one improvement. No headings, no preamble.""";

    public record AiSummary(boolean configured, String text, Instant generatedAt) {
    }

    private record Cached(AiSummary summary, Instant at) {
    }

    private final AnalyticsService analytics;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final String apiKey;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();
    private volatile AnthropicClient client;

    public AiSummaryService(AnalyticsService analytics, ObjectMapper objectMapper, Clock clock,
                            @Value("${ANTHROPIC_API_KEY:}") String apiKey) {
        this.analytics = analytics;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.apiKey = apiKey;
    }

    public boolean configured() {
        return apiKey != null && !apiKey.isBlank();
    }

    public AiSummary summary(String language, boolean refresh) {
        if (!configured()) {
            return new AiSummary(false, null, null);
        }
        String lang = "km".equals(language) ? "km" : "en";
        String key = TenantContext.current() + ":" + lang;
        Cached cached = cache.get(key);
        if (!refresh && cached != null && cached.at().plus(CACHE_FOR).isAfter(clock.instant())) {
            return cached.summary();
        }
        AnalyticsService.Overview overview = analytics.overview();
        String snapshot;
        try {
            snapshot = objectMapper.writeValueAsString(Map.of("figures", overview.figures(),
                    "insights", overview.insights().stream().map(i -> Map.of("code", i.code(), "severity", i.severity(), "params", i.params())).toList()));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        String instruction = lang.equals("km") ? "Write the recommendations in Khmer." : "Write the recommendations in English.";

        MessageCreateParams params = MessageCreateParams.builder()
                .model(MODEL)
                .maxTokens(16000L)
                .system(SYSTEM)
                .addUserMessage(instruction + "\n\nFarm snapshot:\n" + snapshot)
                // If a safety classifier declines, let the API retry on a suitable fallback model
                .addBeta("server-side-fallback-2026-07-01")
                .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
                .build();
        try {
            BetaMessage message = client().beta().messages().create(params);
            if (message.stopReason().map(BetaStopReason.REFUSAL::equals).orElse(false)) {
                throw new BadRequestException("The AI declined to summarize this data");
            }
            String text = message.content().stream()
                    .flatMap(block -> block.text().stream())
                    .map(block -> block.text())
                    .collect(Collectors.joining("\n"))
                    .trim();
            AiSummary summary = new AiSummary(true, text, clock.instant());
            cache.put(key, new Cached(summary, clock.instant()));
            return summary;
        } catch (AnthropicException e) {
            log.warn("AI summary failed: {}", e.getMessage());
            throw new BadRequestException("The AI summary isn't available right now");
        }
    }

    private AnthropicClient client() {
        if (client == null) {
            synchronized (this) {
                if (client == null) {
                    client = AnthropicOkHttpClient.builder().apiKey(apiKey).build();
                }
            }
        }
        return client;
    }
}
