package io.github.brunorafael7.bugtrail;

import io.github.brunorafael7.bugtrail.engine.ConnectionCheck;
import io.github.brunorafael7.bugtrail.engine.Engine;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class BugTrailApplication {

    public static void main(String[] args) {
        SpringApplication.run(BugTrailApplication.class, args);
    }

    /** The engine in use. Return another one here to replace it. */
    @Bean
    public Engine engine() {
        return new ConnectionCheck();
    }
}
