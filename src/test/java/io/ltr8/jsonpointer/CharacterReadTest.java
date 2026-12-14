/*
 * Copyright (c) 2026, Litterat Pty Ltd. All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.ltr8.jsonpointer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Main code reads a character through {@link PointerScanner#charAt} alone. The sources are read, since no answer shows it:
 * a {@code charAt} on the sequence itself is right, and several times slower where a program passes other sequences than
 * a {@code String}.
 */
class CharacterReadTest {

    private static final Pattern DIRECT = Pattern.compile("(?<!PointerScanner)\\.charAt\\(|::charAt"
            + "|\\.(chars|codePoints)\\(\\)|Character\\.codePoint(At|Before)\\(");

    @Test
    void everyCharacterIsReadThroughTheScanners() throws IOException {
        List<String> found = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path source : files.filter(file -> file.toString().endsWith(".java")).sorted().toList()) {
                for (String line : Files.readAllLines(source)) {
                    if (DIRECT.matcher(line).find() && !line.strip().startsWith("*")) {
                        found.add(source.getFileName() + ": " + line.strip());
                    }
                }
            }
        }
        assertEquals(List.of(
                "PointerScanner.java: return text instanceof String string ? string.charAt(i) : text.charAt(i);"), found);
    }
}
