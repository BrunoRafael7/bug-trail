package io.github.brunorafael7.bugtrail.project;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.brunorafael7.bugtrail.model.Project;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.UnaryOperator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Keeps the project in one JSON file. */
@Component
public class ProjectStore {

    private final ObjectMapper mapper;
    private final Path file;

    public ProjectStore(ObjectMapper mapper, @Value("${bugtrail.data-file}") String file) {
        this.mapper = mapper;
        this.file = Path.of(file).toAbsolutePath();
    }

    public synchronized Project load() {
        if (!Files.exists(file)) {
            return Project.empty();
        }
        try {
            return mapper.readValue(file.toFile(), Project.class);
        } catch (IOException e) {
            throw new UncheckedIOException("Can't read " + file, e);
        }
    }

    /** Changes the saved project and returns the new version. */
    public synchronized Project update(UnaryOperator<Project> change) {
        Project project = change.apply(load());
        try {
            Files.createDirectories(file.getParent());
            Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
            mapper.writerWithDefaultPrettyPrinter().writeValue(temporary.toFile(), project);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("Can't write " + file, e);
        }
        return project;
    }
}
