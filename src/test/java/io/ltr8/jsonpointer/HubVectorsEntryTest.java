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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.vectors.HubSuite.Counts;
import io.ltr8.vectors.HubSuite.Judge;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.opentest4j.AssertionFailedError;

/**
 * The port's entry point into the suite, {@link HubVectorsTest#tests}, over a planted suite: that it judges each case
 * through the reader's own faults and holds each of its tallies over the suite to its figure, and not only that each
 * check, called alone, holds.
 */
class HubVectorsEntryTest {

    private static final String README = """
            # A planted suite

            The cases are written to version 3 of the case format.

            <!-- common: begin -->
            <!-- common: end -->

            ## The writer's reasons

            | Reason | Of | What is wrong |
            |---|---|---|
            | `LONE_SURROGATE` | `pointer`, `fragment` | a lone surrogate |

            ## The writer's options

            No option of this library is a writer's.

            ## The capabilities

            | Capability | Cases | What |
            |---|---|---|
            | `write_reasons` | 0 | its write's refusal carries no reason |
            | `count` | 1 | its length refusal carries no count |
            """;

    /**
     * A pointer read and written; a pointer refused for its length, with its count; and a fragment read under a
     * {@code min_length} that its written, of the fewest encodings, breaks: a spelling out of bounds.
     */
    private static final String CASES = """
            {"family": "fam", "about": "A test.", "cases": [
            {"id": "fam.1", "format": "pointer", "input": "/a", "accepted": ["a"], "written": "%s"},
            {"id": "fam.2", "format": "pointer", "options": {"max_length": 1}, "input": "/a", \
            "refused": {"constraint": "max_length", "count": 2}},
            {"id": "fam.3", "format": "fragment", "options": {"min_length": 4}, "input": "/%%41", "accepted": ["A"], \
            "written": "/A"}
            ]}
            """;

    private static Path suite(Path dir, String written) throws IOException {
        return suite(dir, written, README);
    }

    private static Path suite(Path dir, String written, String readme) throws IOException {
        Files.writeString(dir.resolve("README.md"), readme, StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("fam.json"), CASES.formatted(written), StandardCharsets.US_ASCII);
        return dir;
    }

    /** Runs every test the entry point makes, in order, and answers the first failure, or null. */
    private static Throwable run(Path cases, int counted, int outOfBounds, Judge judge) throws Throwable {
        return run(cases, counted, outOfBounds, null, judge);
    }

    private static Throwable run(Path cases, int counted, int outOfBounds, Map<String, Integer> asked, Judge judge)
            throws Throwable {
        List<DynamicTest> tests = new ArrayList<>(HubVectorsTest.tests(cases, new Counts(3, Map.of()), counted,
                outOfBounds, asked, judge));
        for (DynamicTest test : tests) {
            try {
                test.getExecutable().execute();
            } catch (AssertionFailedError e) {
                return e;
            }
        }
        return null;
    }

    @Test
    void thePlantedSuiteHoldsAndAWrongAnswerFailsIt(@TempDir Path dir) throws Throwable {
        assertNull(run(suite(dir, "/a"), 1, 1, HubVectorsTest::judge));
        Throwable wrong = run(suite(dir, "/b"), 1, 1, HubVectorsTest::judge);
        assertTrue(wrong != null && wrong.getMessage().contains("fam.1"), String.valueOf(wrong));
    }

    /** A README whose writer's reasons are not the reader's fails the entry point. */
    @Test
    void theEntryPointHoldsTheWritersReasonsToTheReadmes(@TempDir Path dir) throws Throwable {
        String row = "| `LONE_SURROGATE` | `pointer`, `fragment` | a lone surrogate |\n";
        Throwable dropped = run(suite(dir, "/a", README.replace(row, "")), 1, 1, HubVectorsTest::judge);
        assertTrue(dropped != null && dropped.getMessage().contains("The writer's reasons of fragment"),
                String.valueOf(dropped));
    }

    /** A judge that does not pass each case through the reader's own faults is seen by the tally of cases judged. */
    @Test
    void aJudgeThatBypassesTheReadersOwnFaultsFails(@TempDir Path dir) throws Throwable {
        Throwable bypassed = run(suite(dir, "/a"), 0, 0, c -> List.of());
        assertTrue(bypassed != null && bypassed.getMessage().contains("the cases judged with the reader's own faults"),
                String.valueOf(bypassed));
    }

    /**
     * The entry point holds the count of each entry point asked over the suite to the figure it is given: one more
     * of any, or one less, fails it, and so does a figure of its own where an entry point was never asked.
     */
    @Test
    void theEntryPointHoldsTheEntryPointsAskedToTheirFigures(@TempDir Path dir) throws Throwable {
        Path cases = suite(dir, "/a");
        assertNull(run(cases, 1, 1, HubVectorsTest::judge));
        Map<String, Integer> asked = Entries.counted();
        assertEquals(Set.copyOf(Entries.NAMES), Entries.bases(asked.keySet()),
                "the planted suite asks every entry point");
        assertNull(run(cases, 1, 1, asked, HubVectorsTest::judge));
        for (String name : List.of("readJsonPointer(CharSequence, int, int)[Recording]", "write(StringBuilder, List)")) {
            for (int by : new int[] {1, -1}) {
                Map<String, Integer> wrong = new TreeMap<>(asked);
                wrong.merge(name, by, Integer::sum);
                Throwable failed = run(cases, 1, 1, wrong, HubVectorsTest::judge);
                assertTrue(failed != null && failed.getMessage().contains("the count of each entry point"),
                        String.valueOf(failed));
            }
        }
        Map<String, Integer> fewer = new TreeMap<>(asked);
        fewer.remove("isValid(byte[], int, int)");
        assertNotNull(run(cases, 1, 1, fewer, HubVectorsTest::judge));
    }

    /** The entry point holds the counts compared and the spellings out of bounds to the figures it is given. */
    @Test
    void theEntryPointHoldsItsTallies(@TempDir Path dir) throws Throwable {
        Path cases = suite(dir, "/a");
        Throwable counted = run(cases, 2, 1, HubVectorsTest::judge);
        assertTrue(counted != null && counted.getMessage().contains("whose count was compared"),
                String.valueOf(counted));
        Throwable bounds = run(cases, 1, 2, HubVectorsTest::judge);
        assertTrue(bounds != null && bounds.getMessage().contains("spellings out of bounds"), String.valueOf(bounds));
    }
}
