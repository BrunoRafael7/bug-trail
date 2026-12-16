package io.github.brunorafael7.bugtrail.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.brunorafael7.bugtrail.model.Answer;
import io.github.brunorafael7.bugtrail.model.ApiSettings;
import io.github.brunorafael7.bugtrail.openapi.Operation;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

/** Calls the API under test. */
public class ApiClient {

    /** An answer and its JSON. {@code json} is a missing node when the body isn't JSON. */
    public record Reply(Answer answer, JsonNode json) {}

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .followRedirects(HttpClient.Redirect.NEVER)
            .proxy(HttpClient.Builder.NO_PROXY)
            .connectTimeout(TIMEOUT)
            .build();
    private final ObjectMapper mapper;
    private final ApiSettings settings;
    private final Operation reset;
    private final AtomicLong calls = new AtomicLong();

    /**
     * @param reset the operation that restores the data, or null when there is none
     */
    public ApiClient(ObjectMapper mapper, ApiSettings settings, Operation reset) {
        this.mapper = mapper;
        this.settings = settings;
        this.reset = reset;
    }

    /** Makes one call. Use null as the body to send none. */
    public Answer send(String method, String path, JsonNode body) {
        return sendForJson(method, path, body).answer();
    }

    /** Like {@link #send}, and also returns the JSON, such as the id of what was created. */
    public Reply sendForJson(String method, String path, JsonNode body) {
        HttpResponse<String> response;
        try {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(settings.baseUrl() + path))
                    .timeout(TIMEOUT)
                    .method(method, body == null
                            ? BodyPublishers.noBody()
                            : BodyPublishers.ofString(body.toString()));
            if (body != null) {
                request.header("Content-Type", "application/json");
            }
            if (!settings.keyHeader().isEmpty()) {
                request.header(settings.keyHeader(), settings.keyValue());
            }
            calls.incrementAndGet();
            response = http.send(request.build(), BodyHandlers.ofString());
        } catch (IllegalArgumentException e) {
            throw new ApiUnavailableException(
                    "The call " + method + " " + path + " isn't valid. Check the key header and the address.", e);
        } catch (HttpTimeoutException e) {
            throw new ApiUnavailableException(
                    method + " " + path + " took more than 10 seconds to answer.", e);
        } catch (IOException e) {
            throw new ApiUnavailableException(
                    "The API at " + settings.baseUrl() + " didn't answer. Check that it's running.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiUnavailableException("The test was interrupted.", e);
        }
        JsonNode json = parse(response.body());
        JsonNode code = json.path("code");
        return new Reply(
                new Answer(response.statusCode(), code.isValueNode() && !code.isNull() ? code.asText() : null),
                json);
    }

    /** Restores the starting data, when a reset operation was chosen. */
    public void reset() {
        if (reset == null) {
            return;
        }
        Answer answer = send(reset.method(), reset.path(), null);
        if (answer.status() >= 300) {
            throw new ApiUnavailableException(
                    "The reset call " + reset.id() + " answered " + answer.status()
                            + ". Check the key and the reset operation on the API screen.", null);
        }
    }

    public long calls() {
        return calls.get();
    }

    private JsonNode parse(String text) {
        try {
            JsonNode json = mapper.readTree(text);
            return json == null ? mapper.missingNode() : json;
        } catch (JsonProcessingException e) {
            return mapper.missingNode();
        }
    }
}
