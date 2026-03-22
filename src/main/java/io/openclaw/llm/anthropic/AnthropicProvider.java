package io.openclaw.llm.anthropic;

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
 * {@link LlmProvider} implementation backed by the Anthropic Messages API.
 *
 * <p>Automatically retries on HTTP 429 (rate-limit) and 5xx errors
 * with exponential back-off (up to {@value MAX_ATTEMPTS} attempts).
 */
public class AnthropicProvider implements LlmProvider {

    private static final Logger log = LoggerFactory.getLogger(AnthropicProvider.class);

    static final String API_URL         = "https://api.anthropic.com/v1/messages";
    static final String ANTHROPIC_VERSION = "2023-06-01";

    private static final int   MAX_ATTEMPTS  = 3;
    private static final long  RETRY_BASE_MS = 500L;
    private static final MediaType JSON_MEDIA = MediaType.get("application/json; charset=utf-8");
    private static final ObjectMapper MAPPER  = new ObjectMapper();

    private final String       apiKey;
    private final OkHttpClient httpClient;

    /** Internal transport abstraction — overridden in tests. */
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

    /** Production constructor — uses a real OkHttpClient. */
    public AnthropicProvider(String apiKey) {
        this.apiKey = apiKey;
        this.httpClient = new OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .build();
        this.transport = this::callHttp;
    }

    /** Package-private: allows tests to inject a custom transport. */
    AnthropicProvider(SseTransport transport) {
        this.apiKey     = "test";
        this.httpClient = null;
        this.transport  = transport;
    }

    // -------------------------------------------------------------------------
    // LlmProvider
    // -------------------------------------------------------------------------

    @Override
    public String getName() { return "anthropic"; }

    @Override
    public Stream<LlmDelta> stream(LlmRequest request) {
        ObjectNode body = AnthropicRequestBuilder.build(request);

        int attempt = 0;
        while (true) {
            attempt++;
            try {
                BufferedReader reader = transport.execute(body);
                List<LlmDelta> deltas = AnthropicSseParser.parse(reader);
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
                throw new LlmException("io_error", "I/O error reading Anthropic SSE stream", e);
            }
        }
    }

    // -------------------------------------------------------------------------
    // HTTP transport (real OkHttp)
    // -------------------------------------------------------------------------

    private BufferedReader callHttp(ObjectNode body)
            throws SseTransport.HttpStatusException, IOException {

        String json = MAPPER.writeValueAsString(body);
        RequestBody reqBody = RequestBody.create(json, JSON_MEDIA);

        Request request = new Request.Builder()
            .url(API_URL)
            .header("x-api-key",          apiKey)
            .header("anthropic-version",   ANTHROPIC_VERSION)
            .header("content-type",        "application/json")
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
            throw new IOException("Empty response body from Anthropic API");
        }
        return new BufferedReader(new InputStreamReader(responseBody.byteStream(), StandardCharsets.UTF_8));
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static String httpErrorCode(int status) {
        return switch (status) {
            case 401 -> "authentication_error";
            case 403 -> "permission_error";
            case 404 -> "not_found_error";
            case 429 -> "rate_limit_error";
            case 500 -> "api_error";
            case 529 -> "overloaded_error";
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
