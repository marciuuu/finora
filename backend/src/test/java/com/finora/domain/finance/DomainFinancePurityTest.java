package com.finora.domain.finance;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class DomainFinancePurityTest {

    private static final List<String> FORBIDDEN_IMPORT_PREFIXES = List.of(
            "import org.springframework.",
            "import jakarta.",
            "import java.sql.",
            "import javax.sql."
    );

    private static final Pattern FLOATING_POINT_TYPE_PATTERN = Pattern.compile(
            "\\b(float|double|Float|Double)\\b"
    );

    @Test
    void domainFinancePackageHasZeroFrameworkSqlOrFloatingPointTypes() throws IOException {
        Path domainFinanceDir = Path.of("src/main/java/com/finora/domain/finance");
        assertThat(domainFinanceDir).exists().isDirectory();

        try (Stream<Path> files = Files.walk(domainFinanceDir)) {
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
                    assertThat(FLOATING_POINT_TYPE_PATTERN.matcher(trimmed).find())
                            .as("Forbidden floating-point type in %s: %s", javaFile, trimmed)
                            .isFalse();
                }
            }
        }
    }
}
