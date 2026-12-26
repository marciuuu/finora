package com.finora.domain.idempotency;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class DomainIdempotencyPurityTest {

    private static final List<String> FORBIDDEN_IMPORT_PREFIXES = List.of(
            "import org.springframework.",
            "import jakarta.",
            "import java.sql.",
            "import javax.sql."
    );

    @Test
    void domainIdempotencyPackageHasZeroFrameworkOrSqlImports() throws IOException {
        Path domainIdempotencyDir = Path.of("src/main/java/com/finora/domain/idempotency");
        assertThat(domainIdempotencyDir).exists().isDirectory();

        try (Stream<Path> files = Files.walk(domainIdempotencyDir)) {
            List<Path> javaFiles = files
                    .filter(path -> path.toString().endsWith(".java"))
                    .toList();
            assertThat(javaFiles).isNotEmpty();

            for (Path javaFile : javaFiles) {
                List<String> lines = Files.readAllLines(javaFile);
                for (String line : lines) {
                    String trimmed = line.trim();
                    for (String forbidden : FORBIDDEN_IMPORT_PREFIXES) {
                        assertThat(trimmed)
                                .as("Forbidden import in %s: %s", javaFile, trimmed)
                                .doesNotStartWith(forbidden);
                    }
                }
            }
        }
    }
}
