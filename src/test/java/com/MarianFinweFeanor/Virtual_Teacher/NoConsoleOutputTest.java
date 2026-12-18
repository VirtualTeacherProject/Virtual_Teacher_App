package com.MarianFinweFeanor.Virtual_Teacher;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Audit issue 20: application code logs through SLF4J, never to the console. Debug prints
 * had written users' emails to stdout on every user search and course list view.
 */
class NoConsoleOutputTest {

    private static final Path MAIN_SOURCES = Path.of("src/main/java");
    private static final Pattern CONSOLE_OUTPUT =
            Pattern.compile("System\\.(out|err)\\.|\\.printStackTrace\\(");

    @Test
    void mainSources_shouldNotWriteToTheConsole() throws IOException {
        assertTrue(Files.isDirectory(MAIN_SOURCES), "run from the project root");
        List<String> offenders;
        try (Stream<Path> files = Files.walk(MAIN_SOURCES)) {
            offenders = files.filter(path -> path.toString().endsWith(".java"))
                    .flatMap(NoConsoleOutputTest::consoleOutputLines)
                    .toList();
        }
        assertEquals(List.of(), offenders, "use an SLF4J logger instead of the console");
    }

    private static Stream<String> consoleOutputLines(Path file) {
        try {
            List<String> lines = Files.readAllLines(file);
            return java.util.stream.IntStream.range(0, lines.size())
                    .filter(i -> CONSOLE_OUTPUT.matcher(lines.get(i)).find())
                    .mapToObj(i -> MAIN_SOURCES.relativize(file) + ":" + (i + 1) + ": " + lines.get(i).trim());
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
