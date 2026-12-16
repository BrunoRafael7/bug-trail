package io.github.brunorafael7.bugtrail.project;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.brunorafael7.bugtrail.model.Project;
import io.github.brunorafael7.bugtrail.model.RunState;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** The library example that comes with BugTrail. */
@Component
public class Examples {

    private final ObjectMapper mapper;

    public Examples(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public Project project() {
        return read("library-project.json", Project.class)
                .withOpenapi(read("library-openapi.json", JsonNode.class));
    }

    public RunState result() {
        return read("library-result.json", RunState.class);
    }

    private <T> T read(String name, Class<T> type) {
        try (InputStream input = new ClassPathResource("examples/" + name).getInputStream()) {
            return mapper.readValue(input, type);
        } catch (IOException e) {
            throw new UncheckedIOException("Can't read the example " + name, e);
        }
    }
}
