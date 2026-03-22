package io.openclaw.llm.qwen;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.openclaw.llm.*;
import okhttp3.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * {@link LlmProvider} backed by Qwen (通义千问) via the DashScope OpenAI-compatible API.
 *
 * <p>Endpoint: {@code https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions}
 *
 * <p>Authentication: {@code Authorization: Bearer {DASHSCOPE_API_KEY}}
 *
 * <p>Automatically retries on HTTP 429 and 5xx with exponential back-off.
 */
public class QwenProvider implements LlmProvider {

    private static final Logger log = LoggerFactory.getLogger(QwenProvider.class);

    static final String DEFAULT_API_URL = "https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions";

    private static final int  MAX_ATTEMPTS  = 3;
    private static final long RETRY_BASE_MS = 500L;
    private static final MediaType JSON_MEDIA = MediaType.get("application/json; charset=utf-8");
    private static final ObjectMapper MAPPER  = new ObjectMapper();

    private final String       apiKey;
    private final String       apiUrl;
    private final OkHttpClient httpClient;

    // -------------------------------------------------------------------------
    // Injectable transport (for tests)
    // -------------------------------------------------------------------------

    @FunctionalInterface
    interface SseTransport {
        BufferedReader execute(ObjectNode body) throws HttpStatusException, IOException;

        class HttpStatusException extends Exception {
            final int statusCode;
            HttpStatusException(int statusCode, String body) {
                super("HTTP " + statusCode + ": " + body);
                this.statusCode = statusCode;
            }
        }
    }

    private final SseTransport transport;

    // -------------------------------------------------------------------------
    // Constructors
    // -------------------------------------------------------------------------

    /** Production constructor — uses default DashScope endpoint. */
    public QwenProvider(String apiKey) {
        this(apiKey, null);
    }

    /**
     * Production constructor with optional custom base URL.
     *
     * @param apiKey  DashScope API key
     * @param baseUrl optional endpoint override (e.g. "https://coding.dashscope.aliyuncs.com/v1");
     *                null/blank means use the default DashScope endpoint
     */
    public QwenProvider(String apiKey, String baseUrl) {
        this.apiKey  = apiKey;
        this.apiUrl  = (baseUrl != null && !baseUrl.isBlank())
            ? baseUrl.stripTrailing().replaceAll("/+$", "") + "/chat/completions"
            : DEFAULT_API_URL;
        this.httpClient = new OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .build();
        this.transport = this::callHttp;
    }

    /** Package-private: inject custom transport for tests. */
    QwenProvider(SseTransport transport) {
        this.apiKey     = "test";
        this.apiUrl     = DEFAULT_API_URL;
        this.httpClient = null;
        this.transport  = transport;
    }

    // -------------------------------------------------------------------------
    // LlmProvider
    // -------------------------------------------------------------------------

    @Override
    public String getName() { return "qwen"; }

    @Override
    public Stream<LlmDelta> stream(LlmRequest request) {
        ObjectNode body = QwenRequestBuilder.build(request);

        int attempt = 0;
        while (true) {
            attempt++;
            try {
                BufferedReader reader = transport.execute(body);
                List<LlmDelta> deltas = QwenSseParser.parse(reader);
                return deltas.stream();

            } catch (SseTransport.HttpStatusException e) {
                boolean retryable = e.statusCode == 429 || e.statusCode >= 500;
                if (!retryable || attempt >= MAX_ATTEMPTS) {
                    throw new LlmException(httpErrorCode(e.statusCode), e.getMessage());
                }
                long delay = e.statusCode == 429 ? 1_000L : RETRY_BASE_MS * (1L << (attempt - 1));
                log.warn("HTTP {} — retrying in {}ms (attempt {}/{})",
                    e.statusCode, delay, attempt, MAX_ATTEMPTS);
                sleep(delay);

            } catch (IOException e) {
                throw new LlmException("io_error", "I/O error reading Qwen SSE stream", e);
            }
        }
    }

    // -------------------------------------------------------------------------
    // HTTP transport
    // -------------------------------------------------------------------------

    private BufferedReader callHttp(ObjectNode body)
            throws SseTransport.HttpStatusException, IOException {

        String json = MAPPER.writeValueAsString(body);
        RequestBody reqBody = RequestBody.create(json, JSON_MEDIA);

        Request request = new Request.Builder()
            .url(apiUrl)
            .header("Authorization", "Bearer " + apiKey)
            .header("Content-Type",  "application/json")
            .post(reqBody)
            .build();

        Response response = httpClient.newCall(request).execute();
        if (!response.isSuccessful()) {
            int    code    = response.code();
            String errBody = response.body() != null ? response.body().string() : "";
            response.close();
            throw new SseTransport.HttpStatusException(code, errBody);
        }

        ResponseBody responseBody = response.body();
        if (responseBody == null) {
            throw new IOException("Empty response body from Qwen API");
        }
        return new BufferedReader(
            new InputStreamReader(responseBody.byteStream(), StandardCharsets.UTF_8));
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static String httpErrorCode(int status) {
        return switch (status) {
            case 401 -> "authentication_error";
            case 403 -> "permission_error";
            case 429 -> "rate_limit_error";
            case 500 -> "api_error";
            default  -> "http_" + status;
        };
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("interrupted", "Request interrupted during retry backoff");
        }
    }
}
