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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.jsonpointer.HubVectorsTest.Read;
import io.ltr8.jsonpointer.HubVectorsTest.Refused;
import io.ltr8.jsonpointer.HubVectorsTest.Told;
import io.ltr8.jsonpointer.HubWrites.Answer;
import io.ltr8.jsonpointer.HubWrites.Answered;
import io.ltr8.jsonpointer.HubWrites.Answering;
import io.ltr8.jsonpointer.HubWrites.Judged;
import io.ltr8.jsonpointer.HubWrites.Kind;
import io.ltr8.jsonpointer.JsonPointerConstraintException.Constraint;
import io.ltr8.jsonpointer.JsonPointerSyntaxException.Reason;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Refusal;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;

/**
 * The suite's runner, judged by answers planted in it: each answer a port could give wrongly gives a difference, and
 * the right one none. The suite passing shows a right port agrees with the runner; this shows the runner sees a wrong
 * one, comparison by comparison, which no tally of the runner's own can, since a comparison turned off still counts.
 * Each function the runner builds an expected answer with, and each tally it keeps, is held to its answer here too.
 */
class HubRunnerTest {

    /** How many entry points and questions each of {@link #SHAPES} is held to, and how many calls of the format. */
    private static final List<Integer> REQUIRED = List.of(140, 98, 49, 34, 17, 8);
    private static final List<Integer> ENTRIES = List.of(122, 98, 49, 28, 14, 8);

    private static final Answer LENGTH = Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, 5L, 3L);
    private static final Answer LONE = Answer.refused(Kind.UNWRITABLE, "LONE_SURROGATE", null, null, null);
    private static final Answer ESCAPE = Answer.refused(Kind.SYNTAX, "ESCAPE", 2, null, null);

    /** A judgement of the pass of a caller's refusal, which the planted refusals below answer through. */
    private static Judged judged(Answer expected, List<String> differences) {
        return new Judged(expected, differences, Answering.of(JsonPointerFormat.builder()));
    }

    /** The differences of one write to a sink, judged against {@code expected}. */
    private static List<String> write(Answer expected, Consumer<StringBuilder> write) {
        List<String> differences = new ArrayList<>();
        judged(expected, differences).write("w", write);
        return differences;
    }

    /** The differences of one write into octets, judged against {@code expected}. */
    private static List<String> octets(Answer expected, ToIntFunction<byte[]> write) {
        List<String> differences = new ArrayList<>();
        judged(expected, differences).octets("o", 16, write);
        return differences;
    }

    private static List<String> check(Answer expected, boolean writable) {
        List<String> differences = new ArrayList<>();
        judged(expected, differences).check("c", writable);
        return differences;
    }

    /**
     * A write's pass is held to its refusal: of the library's, its exception, and of a caller's, the answer; a write
     * of tokens to the list it was handed; and a caller's syntax to the very text the write was given.
     */
    @Test
    void aWriteIsHeldToItsPassItsTokensAndItsText() {
        JsonPointerFormat.Builder pointer = JsonPointerFormat.builder().maxLength(1);
        List<String> d = new ArrayList<>();
        new Judged(LENGTH, d).write("w", refusing(LENGTH));
        assertFalse(d.isEmpty(), "the library's pass refused through a caller's refusal");
        d.clear();
        new Judged(Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, 2L, 1L), d)
                .write("w", sink -> pointer.build().write(sink, "/a"));
        assertEquals(List.of(), d);
        Answering answering = Answering.of(pointer);
        new Judged(Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, 2L, 1L), d, answering)
                .write("w", sink -> pointer.build().write(sink, "/a"));
        assertFalse(d.isEmpty(), "a caller's pass refused by the library's exception");
        d.clear();
        new Judged(Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, 2L, 1L), d, answering)
                .write("w", sink -> answering.format.write(sink, "/a"));
        assertEquals(List.of(), d);
        Judged tokens = new Judged(Answer.written("/a"), d);
        HubWrites.Listed read = new HubWrites.Listed(List.of("a"));
        JsonPointerFormat.STANDARD.write(new StringBuilder(), read);
        tokens.read("w", read);
        assertEquals(List.of(), d);
        tokens.read("w", new HubWrites.Listed(List.of("a")));
        assertFalse(d.isEmpty(), "tokens never read");
        d.clear();
        HubWrites.Listed checked = new HubWrites.Listed(List.of("a"));
        assertTrue(JsonPointerFormat.STANDARD.isWritable(checked));
        tokens.read("c", checked);
        assertEquals(List.of(), d);
        Answering syntax = Answering.of(JsonPointerFormat.builder());
        Judged text = new Judged(ESCAPE, d, syntax);
        String given = "/a~";
        text.write("w", sink -> syntax.format.write(sink, given));
        text.handed("w", given);
        assertEquals(List.of(), d);
        text.write("w", sink -> syntax.format.write(sink, given));
        text.handed("w", new String(given));
        assertFalse(d.isEmpty(), "another text handed to a caller's syntax");
    }

    private static Consumer<StringBuilder> refusing(Answer answer) {
        return sink -> {
            throw new Answered(answer);
        };
    }

    /** A write of {@code text} into octets at the runner's offset, answering the index after it. */
    private static ToIntFunction<byte[]> writing(String text) {
        return into -> {
            byte[] octets = text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            System.arraycopy(octets, 0, into, HubWrites.AT, octets.length);
            return HubWrites.AT + octets.length;
        };
    }

    @Test
    void aWriteJudgedAgainstItsTextSeesEveryWrongAnswer() {
        Answer expected = Answer.written("/a");
        assertEquals(List.of(), write(expected, sink -> sink.append("/a")));
        assertFalse(write(expected, sink -> sink.append("/b")).isEmpty(), "another text");
        assertFalse(write(expected, refusing(LENGTH)).isEmpty(), "a refusal for a text written");
        assertEquals(List.of(), check(expected, true));
        assertFalse(check(expected, false).isEmpty(), "a check that answers false of a text written");
        assertEquals(List.of(), octets(expected, writing("/a")));
        assertFalse(octets(expected, writing("/b")).isEmpty(), "another text into octets");
        assertFalse(octets(expected, into -> {
            into[0] = 'x';
            return writing("/a").applyAsInt(into);
        }).isEmpty(), "octets written outside the text answered");
        assertFalse(octets(expected, into -> {
            throw new Answered(LENGTH);
        }).isEmpty(), "a refusal into octets for a text written");
    }

    @Test
    void aRefusedWriteSeesEveryWrongAnswer() {
        assertEquals(List.of(), write(LENGTH, refusing(LENGTH)));
        assertFalse(write(LENGTH, sink -> sink.append("/a")).isEmpty(), "a text written for a refusal");
        assertFalse(write(LENGTH, refusing(Answer.refused(Kind.SYNTAX, "MAX_LENGTH", null, 5L, 3L))).isEmpty(),
                "another kind");
        assertFalse(write(LENGTH, refusing(Answer.refused(Kind.CONSTRAINT, "MIN_LENGTH", null, 5L, 3L))).isEmpty(),
                "another constraint");
        assertFalse(write(LENGTH, refusing(Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, 6L, 3L))).isEmpty(),
                "another count");
        assertFalse(write(LENGTH, refusing(Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, null, 3L))).isEmpty(),
                "no count");
        assertFalse(write(LENGTH, refusing(Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, 5L, 4L))).isEmpty(),
                "another bound");
        assertFalse(write(LENGTH, sink -> {
            sink.append('/');
            throw new Answered(LENGTH);
        }).isEmpty(), "a sink appended to before the refusal");
        assertFalse(check(LENGTH, true).isEmpty(), "a check that answers true of a refusal");
        assertEquals(List.of(), octets(LENGTH, into -> {
            throw new Answered(LENGTH);
        }));
        assertFalse(octets(LENGTH, into -> {
            into[HubWrites.AT] = '/';
            throw new Answered(LENGTH);
        }).isEmpty(), "a destination written to before the refusal");
        assertFalse(octets(LENGTH, writing("/a")).isEmpty(), "octets written for a refusal");
        assertEquals(List.of(), write(LONE, refusing(LONE)));
        assertFalse(write(LONE, refusing(Answer.refused(Kind.UNWRITABLE, "ENCODING", null, null, null))).isEmpty(),
                "another writer's reason");
        assertFalse(write(LONE, refusing(Answer.refused(Kind.SYNTAX, "LONE_SURROGATE", null, null, null))).isEmpty(),
                "a writer's reason of another kind");
        assertFalse(write(LONE, refusing(LENGTH)).isEmpty(), "a length where a writer's reason is first");
        assertEquals(List.of(), write(ESCAPE, refusing(ESCAPE)));
        assertFalse(write(ESCAPE, refusing(Answer.refused(Kind.SYNTAX, "ESCAPE", 3, null, null))).isEmpty(),
                "another index of a write of a text");
        assertFalse(write(ESCAPE, refusing(Answer.refused(Kind.SYNTAX, "START", 2, null, null))).isEmpty(),
                "another reason of a write of a text");
    }

    /**
     * The bound an expected length refusal is held to is the runner's own work, through {@code bounded} and
     * {@code figure}: the default of the form where the case sets no length, and the case's figure where it does. A
     * wrong bound fails against each, and a length expected with no bound is a fault of the reader.
     */
    @Test
    void anExpectedLengthIsBoundedByTheCaseOrTheDefault() {
        Answer unbounded = Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, 1025L, null);
        Answer pointer = unbounded.bounded("pointer", null);
        assertEquals(1024L, pointer.bound());
        assertEquals(8192L, unbounded.bounded("fragment", null).bound());
        assertEquals(List.of(), write(pointer, refusing(Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, 1025L,
                1024L))));
        assertFalse(write(pointer, refusing(Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, 1025L, 8192L)))
                .isEmpty(), "a bound other than the default");
        Answer set = unbounded.bounded("pointer", Map.of("max_length", BigInteger.valueOf(3)));
        assertEquals(3L, set.bound());
        Answer least = Answer.refused(Kind.CONSTRAINT, "MIN_LENGTH", null, 2L, null)
                .bounded("fragment", Map.of("min_length", BigInteger.TEN));
        assertEquals(10L, least.bound());
        assertEquals(0L, HubWrites.figure("pointer", null, "min_length"));
        assertEquals(LONE, LONE.bounded("pointer", Map.of("max_length", BigInteger.TEN)));
        assertFalse(write(unbounded, refusing(Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, 1025L, 1024L)))
                .isEmpty(), "a length expected with no bound is a fault of the reader");
    }

    /** The expected answer of a case's refusal: of its kind, by whether its reason is a writer's, and its count. */
    @Test
    void aCasesRefusalIsExpectedOfItsKind() {
        assertEquals(LONE, HubWrites.expected(new Refusal("LONE_SURROGATE", null, null, false),
                HubVectorsTest.WRITER_REASONS, null));
        assertEquals(Answer.refused(Kind.SYNTAX, "ENCODING", 4, null, null), HubWrites.expected(
                new Refusal("ENCODING", 4, null, false), HubVectorsTest.WRITER_REASONS, 4));
        assertEquals(Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, 5L, null), HubWrites.expected(
                new Refusal(null, null, "max_length", false, 5L), HubVectorsTest.WRITER_REASONS, null));
    }

    /** The library's refusals and a caller's are each taken as the answer they carry, of the format they are of. */
    @Test
    void eachRefusalIsTakenAsWhatItCarries() {
        assertEquals(Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, 5L, 3L), HubWrites.answer(() -> {
            throw new JsonPointerConstraintException(Constraint.MAX_LENGTH, 3, 5);
        }));
        assertEquals(Answer.refused(Kind.SYNTAX, "ESCAPE", 2, null, null), HubWrites.answer(() -> {
            throw new JsonPointerSyntaxException(Reason.ESCAPE, 2);
        }));
        assertEquals(LONE, HubWrites.answer(() -> {
            throw new JsonPointerTextException(JsonPointerTextException.Reason.LONE_SURROGATE);
        }));
        assertNull(HubWrites.answer(() -> { }));
        Answering answering = new Answering();
        answering.format = JsonPointerFormat.STANDARD;
        Answer own = ((Answered) answering.length(JsonPointerFormat.STANDARD, Constraint.MAX_LENGTH, 5, 3)).answer;
        assertEquals(LENGTH, own);
        Answer other = ((Answered) answering.length(JsonPointerFormat.FRAGMENT, Constraint.MAX_LENGTH, 5, 3)).answer;
        assertFalse(write(LENGTH, refusing(other)).isEmpty(), "a refusal handed another format than its own");
        assertEquals(LONE, ((Answered) answering.unwritable(JsonPointerFormat.STANDARD,
                JsonPointerTextException.Reason.LONE_SURROGATE)).answer);
        assertEquals(ESCAPE, ((Answered) answering.syntax("/a~", JsonPointerFormat.STANDARD, Reason.ESCAPE, 2)).answer);
    }

    private static Case refusedCase(String format, Map<String, Object> options, String input, Refusal refused) {
        return new Case("t.1", format, options, input, null, null, refused, null, null);
    }

    /**
     * A case's own faults of the reader: a count stated and never compared, and an entry point required and not
     * asked; and the suite's tallies, of the cases judged and of those whose count was compared.
     */
    @Test
    void aCaseLeftUncomparedOrUnaskedIsAFaultOfTheReader() {
        Case length = refusedCase("pointer", null, "/a", new Refusal(null, null, "max_length", false, 2L));
        int judged = HubWrites.judgedSince();
        int compared = HubWrites.comparedSince();
        assertFalse(HubWrites.judged(length, List.of(), Map.of(), List::of).isEmpty(), "a count never compared");
        assertEquals(compared, HubWrites.comparedSince());
        assertEquals(List.of(), HubWrites.judged(length, List.of(), Map.of(), () -> {
            HubWrites.differs(2L, 2L);
            return List.of();
        }));
        assertEquals(compared + 1, HubWrites.comparedSince());
        assertEquals(judged + 2, HubWrites.judgedSince());
        Case accepted = new Case("t.2", "pointer", null, "/a", null, null, null, List.of("a"), "/a");
        assertFalse(HubWrites.judged(accepted, List.of("w"), Map.of(), List::of).isEmpty(), "an entry point not asked");
        assertEquals(List.of(), HubWrites.judged(accepted, List.of("w"), Map.of(), () -> {
            HubWrites.ask("w");
            return List.of();
        }));
        assertEquals(List.of(), HubWrites.judged(accepted, List.of("the format's w"), Map.of(), () -> {
            HubWrites.whose("the format's ");
            HubWrites.ask("w");
            return List.of();
        }));
        assertFalse(HubWrites.differs(2L, 2L));
        assertFalse(!HubWrites.differs(2L, 3L), "a count that differs");
    }

    /** A case judged with nothing asked is a fault of the reader for every entry point the port has for it. */
    @Test
    void aCaseIsHeldToEveryEntryPointThePortHasForIt() {
        Case accepted = new Case("t.2", "pointer", null, "/a", null, null, null, List.of("a"), "/a");
        List<String> required = HubVectorsTest.required(accepted);
        assertTrue(required.size() > 40, required::toString);
        List<String> unasked = HubVectorsTest.judge(accepted, List::of);
        List<String> faults = new ArrayList<>();
        HubVectorsTest.entries(required).forEach((entry, times) -> faults.add("fault of the reader: it asked " + entry
                + " 0 times, where the case's shape asks it " + times));
        required.forEach(name -> faults.add("fault of the reader: it asked no " + name));
        assertEquals(faults, unasked);
        assertEquals(List.of(), HubVectorsTest.judge(accepted));
        List<String> twice = HubVectorsTest.judge(accepted, () -> {
            List<String> differences = HubVectorsTest.judgeCase(accepted);
            Entries.isValid(JsonPointerFormat.STANDARD, "/a");
            return differences;
        });
        assertTrue(twice.stream().anyMatch(f -> f.contains("isValid(CharSequence)[String] ")), twice::toString);
    }

    /**
     * A case of each shape: a text read, a text refused for its syntax and one for its length, a value written, and
     * values refused for their length and for a lone surrogate.
     */
    private static final List<Case> SHAPES = List.of(
            new Case("s.1", "pointer", null, "/a~1b", null, null, null, List.of("a/b"), "/a~1b"),
            new Case("s.2", "pointer", null, "a", null, null, new Refusal("START", 0, null, false), null, null),
            new Case("s.3", "pointer", Map.of("max_length", BigInteger.TWO), "/abc", null, null,
                    new Refusal(null, null, "max_length", false, 4L), null, null),
            new Case("s.4", "pointer", null, null, null, List.of("a"), null, null, "/a"),
            new Case("s.5", "pointer", Map.of("max_length", BigInteger.TWO), null, null, List.of("a", "b"),
                    new Refusal(null, null, "max_length", false, 4L), null, null),
            new Case("s.6", "pointer", null, null, null, List.of("\uD800"),
                    new Refusal("LONE_SURROGATE", null, null, false), null, null));

    private static List<String> judgedShapes() {
        List<String> differences = new ArrayList<>();
        for (Case c : SHAPES) {
            differences.addAll(HubVectorsTest.judge(c));
        }
        return differences;
    }

    /**
     * Each entry point of the format answering wrongly alone, its value or its refusal, fails a case of some shape,
     * and none planted fails none: every answer of every entry point is compared.
     */
    @Test
    void everyEntryPointAnsweringWronglyAloneFails() {
        assertEquals(List.of(), judgedShapes());
        try {
            for (String name : Entries.NAMES) {
                for (Entries.Kind kind : List.of(Entries.Kind.VALUE, Entries.Kind.REFUSAL)) {
                    Entries.plant(new Entries.Plant(name, kind));
                    assertFalse(judgedShapes().isEmpty(), () -> name + " answering a wrong " + kind);
                }
            }
        } finally {
            Entries.plant(null);
        }
        assertEquals(List.of(), judgedShapes());
        assertEquals(34, Entries.NAMES.size());
        assertEquals(34, Set.copyOf(Entries.NAMES).size());
    }

    /**
     * The entry points are the format's reads, writes and checks, each once: every method of {@link Entries} that
     * takes a format first has the parameters of exactly one of the format's after it, and is named in
     * {@link Entries#NAMES} by that method's signature.
     */
    @Test
    void theEntryPointsAreTheFormatsReadsWritesAndChecks() {
        Set<String> format = new TreeSet<>();
        for (Method m : JsonPointerFormat.class.getMethods()) {
            if (m.getDeclaringClass() == JsonPointerFormat.class && !Modifier.isStatic(m.getModifiers())
                    && m.getParameterCount() > 0) {
                format.add(signature(m));
            }
        }
        List<String> entries = new ArrayList<>();
        for (Method m : Entries.class.getDeclaredMethods()) {
            Class<?>[] types = m.getParameterTypes();
            if (m.isSynthetic() || types.length == 0 || types[0] != JsonPointerFormat.class) {
                continue;
            }
            assertTrue(Modifier.isStatic(m.getModifiers()), m::toString);
            List<String> of = new ArrayList<>();
            for (Method f : JsonPointerFormat.class.getMethods()) {
                Class<?>[] takes = f.getParameterTypes();
                if (f.getName().equals(m.getName()) && takes.length == types.length - 1
                        && IntStream.range(0, takes.length).allMatch(i -> takes[i].isAssignableFrom(types[i + 1]))) {
                    of.add(signature(f));
                }
            }
            assertEquals(1, of.size(), () -> m + " is of " + of);
            entries.add(of.get(0));
        }
        assertEquals(format, new TreeSet<>(entries));
        assertEquals(entries.size(), format.size(), "an entry point twice");
        assertEquals(format, new TreeSet<>(Entries.NAMES));
        assertEquals(format, Entries.reflected());
        assertEquals(format, Entries.handled().keySet());
        Entries.handled().forEach((name, of) -> assertEquals(name, of, "the handle looked up under " + name));
        assertEquals(Entries.NAMES.size(), format.size());
    }

    private static String signature(Method m) {
        return m.getName() + Arrays.stream(m.getParameterTypes()).map(Class::getSimpleName)
                .collect(Collectors.joining(", ", "(", ")"));
    }

    /** The ranged entry points by the names counted, each class of text they are asked of apart. */
    private static final List<String> RANGED_NAMES = HubVectorsTest.ASKED.keySet().stream()
            .filter(n -> Entries.ranged().contains(n.replaceFirst("\\[\\w+]$", ""))).sorted().toList();

    /**
     * Each ranged entry point read from 0, or to the end of the text it is given, alone, fails a case of some shape:
     * the text before and after each range is not empty, and every ranged answer is compared.
     */
    @Test
    void everyRangedEntryPointReadingOutsideItsRangeAloneFails() {
        assertEquals(27, RANGED_NAMES.size(), RANGED_NAMES::toString);
        assertEquals(9, RANGED_NAMES.stream().filter(n -> n.endsWith("[Recording]")).count());
        assertEquals(9, RANGED_NAMES.stream().filter(n -> n.endsWith("[String]")).count());
        assertEquals(List.of(), judgedShapes());
        assertEquals(18, Entries.ranged().size(), Entries.ranged()::toString);
        assertTrue(Set.copyOf(Entries.NAMES).containsAll(Entries.ranged()));
        try {
            for (String name : RANGED_NAMES) {
                for (Entries.Kind kind : name.endsWith("[Recording]")
                        ? List.of(Entries.Kind.FROM_ZERO, Entries.Kind.TO_END, Entries.Kind.PEEK)
                        : List.of(Entries.Kind.FROM_ZERO, Entries.Kind.TO_END)) {
                    Entries.plant(new Entries.Plant(name, kind));
                    assertFalse(judgedShapes().isEmpty(), () -> name + " read " + kind);
                }
            }
        } finally {
            Entries.plant(null);
        }
        for (String around : HubVectorsTest.AROUND) {
            assertFalse(around.isEmpty(), "the text around a range is empty");
        }
        assertEquals(6, HubVectorsTest.AROUND.size());
    }

    /**
     * The reads through a caller's refusal and the caller's pass of the writes are refused by the caller's own
     * functions: dropping the refusal from either format's builder fails here.
     */
    @Test
    void theCallersRefusalIsTheOneThatRefuses() {
        assertThrows(Told.class, () -> HubVectorsTest.telling(JsonPointerFormat.builder()).readJsonPointer("a"));
        assertThrows(Told.class,
                () -> HubVectorsTest.telling(JsonPointerFormat.builder().maxLength(1)).readJsonPointer("/ab"));
        Answering answering = Answering.of(JsonPointerFormat.builder().maxLength(1));
        assertThrows(Answered.class, () -> answering.format.write(new StringBuilder(), "/ab"));
        assertThrows(Answered.class, () -> answering.format.write(new StringBuilder(), List.of("ab")));
        assertThrows(Answered.class, () -> Answering.of(JsonPointerFormat.builder()).format
                .write(new StringBuilder(), List.of("\uD800")));
    }

    /** The suite's own entry point holds every entry point's count over the suite to its figure at the pin. */
    @Test
    void theSuitesEntryPointHoldsTheEntryPointsAsked() {
        List<String> names = new HubVectorsTest().everyCaseOfTheHubsSuiteHolds().stream()
                .map(DynamicTest::getDisplayName).toList();
        assertTrue(names.contains("the entry points asked"), names::toString);
        assertEquals(34, Entries.bases(HubVectorsTest.ASKED.keySet()).size());
    }

    /** The entry points each shape asks, under each pass it is asked in, each as often as the shape asks it. */
    @Test
    void eachShapeAsksItsEntryPoints() {
        List<Integer> sizes = SHAPES.stream().map(c -> HubVectorsTest.required(c).size()).toList();
        List<Integer> entries = SHAPES.stream().map(c -> HubVectorsTest.entries(HubVectorsTest.required(c)).values()
                .stream().mapToInt(Integer::intValue).sum()).toList();
        assertEquals(REQUIRED, sizes);
        assertEquals(ENTRIES, entries);
    }

    /** The README's writer's reasons and writer's options, held to the reader's declarations of each format. */
    @Test
    void theWritersReasonsAndOptionsAreTheReadmes() {
        String row = "| `LONE_SURROGATE` | `pointer`, `fragment` | a lone surrogate |\n";
        String readme = "# A suite\n\n## The writer's reasons\n\n| Reason | Of | What is wrong |\n|---|---|---|\n" + row
                + "\n## The writer's options\n\nNo option of this library is a writer's.\n\n## The capabilities\n";
        assertEquals(List.of(), HubVectorsTest.writers(readme, HubVectorsTest.FORMATS));
        assertFalse(HubVectorsTest.writers(readme.replace(row, ""), HubVectorsTest.FORMATS).isEmpty(), "a row dropped");
        assertFalse(HubVectorsTest.writers(readme.replace("`pointer`, `fragment`", "`pointer`"), HubVectorsTest.FORMATS)
                .isEmpty(), "a format dropped from a row");
        assertFalse(HubVectorsTest.writers(readme.replace(row, row + "| `YEAR` | `pointer` | a year |\n"),
                HubVectorsTest.FORMATS).isEmpty(), "a reason the reader does not declare");
        assertFalse(HubVectorsTest.writers(readme.replace("No option of this library is a writer's.\n",
                "| `max_length` | `pointer` | a bound |\n"), HubVectorsTest.FORMATS).isEmpty(), "a writer's option");
        assertFalse(HubVectorsTest.writers(readme.replace(row, row + "| `LONE_SURROGATE` | `uuid` | none |\n"),
                HubVectorsTest.FORMATS).isEmpty(), "a format the reader has not");
        assertFalse(HubVectorsTest.writers(readme.replace("## The writer's options", "## Other"), HubVectorsTest.FORMATS)
                .isEmpty(), "a section missing");
    }

    /** The differences of a read's refusal, judged against the case's. */
    private static String read(Case c, Refused refused) {
        return HubVectorsTest.answered(c, c.input(), 0, false, refused);
    }

    @Test
    void aRefusedReadSeesEveryWrongAnswer() {
        Case length = refusedCase("pointer", Map.of("max_length", BigInteger.ONE), "/a",
                new Refusal(null, null, "max_length", false, 2L));
        assertNull(read(length, new Refused(null, 0, Constraint.MAX_LENGTH, 2, 1)));
        Case both = refusedCase("pointer", Map.of("max_length", BigInteger.ONE, "min_length", BigInteger.ONE), "/a",
                new Refusal(null, null, "max_length", false, 2L));
        assertNull(read(both, new Refused(null, 0, Constraint.MAX_LENGTH, 2, 1)));
        assertFalse(read(both, new Refused(null, 0, Constraint.MIN_LENGTH, 2, 1)) == null,
                "another constraint, of the same count and bound");
        assertFalse(read(length, new Refused(null, 0, Constraint.MAX_LENGTH, 3, 1)) == null, "another count");
        assertFalse(read(length, new Refused(null, 0, Constraint.MAX_LENGTH, 2, 2)) == null, "another bound");
        assertFalse(read(length, new Refused(Reason.START, 0, null, 0, 0)) == null, "a reason for a constraint");
        Case byDefault = refusedCase("fragment", null, "/a", new Refusal(null, null, "max_length", false, 8193L));
        assertNull(read(byDefault, new Refused(null, 0, Constraint.MAX_LENGTH, 8193, 8192)));
        assertFalse(read(byDefault, new Refused(null, 0, Constraint.MAX_LENGTH, 8193, 1024)) == null,
                "another bound than the default");
        Case escape = refusedCase("pointer", null, "/\uD83D\uDE00~", new Refusal("ESCAPE", 2, null, false));
        assertNull(read(escape, new Refused(Reason.ESCAPE, 3, null, 0, 0)));
        assertFalse(read(escape, new Refused(Reason.ESCAPE, 1, null, 0, 0)) == null, "another index");
        assertFalse(read(escape, new Refused(Reason.START, 3, null, 0, 0)) == null, "another reason");
        assertFalse(read(escape, new Refused(null, 0, Constraint.MAX_LENGTH, 3, 1024)) == null,
                "a constraint for a reason");
        Case accepted = new Case("t.2", "pointer", null, "/a", null, null, null, List.of("a"), "/a");
        assertFalse(read(accepted, new Refused(Reason.START, 0, null, 0, 0)) == null, "a refusal of a text accepted");
        Case octets = new Case("t.3", "pointer", null, null, new byte[] {'/', (byte) 0xFF}, null,
                new Refusal("ENCODING", 1, null, false), null, null);
        assertNull(HubVectorsTest.answered(octets, null, 0, true, new Refused(Reason.ENCODING, 1, null, 0, 0)));
        assertFalse(HubVectorsTest.answered(octets, null, 0, true, new Refused(Reason.ENCODING, 0, null, 0, 0))
                == null, "another octet index");
    }

    private static List<String> judged(Read read, Case c) {
        List<String> differences = new ArrayList<>();
        read.judge(c, differences);
        return differences;
    }

    @Test
    void aReadSeesAnotherValueAndAnotherVerdict() {
        Case accepted = new Case("t.2", "pointer", null, "/a", null, null, null, List.of("a"), "/a");
        assertEquals(List.of(), judged(new Read("r", "/a", 0, false, () -> List.of("a")), accepted));
        assertFalse(judged(new Read("r", "/a", 0, false, () -> List.of("b")), accepted).isEmpty(),
                "another value read");
        assertFalse(judged(new Read("r", "/a", 0, false, () -> {
            throw new JsonPointerSyntaxException(Reason.START, 0);
        }), accepted).isEmpty(), "a refusal of a text accepted");
        Case refused = refusedCase("pointer", null, "a", new Refusal("START", 0, null, false));
        assertFalse(judged(new Read("r", "a", 0, false, () -> List.of("a")), refused).isEmpty(),
                "a value read of a text refused");
        assertEquals(List.of(), judged(new Read("r", "a", 0, false, () -> {
            throw new JsonPointerSyntaxException(Reason.START, 0);
        }), refused));
    }

    /** A spelling out of bounds is found by the length the case's own {@code written} breaks, and no other. */
    @Test
    void aSpellingOutOfBoundsIsTheLengthItsWrittenBreaks() {
        Map<String, Object> least = Map.of("min_length", BigInteger.valueOf(13));
        Case shorter = new Case("t.4", "fragment", least, "/%41%41%41%41a", null, null, null, List.of("AAAAa"),
                "/AAAAa");
        assertEquals("min_length", HubVectorsTest.outOfBounds(shorter));
        Case kept = new Case("t.5", "fragment", least, "/%41%41%41%41a", null, null, null, List.of("AAAAa"),
                "/%41%41%41%41a");
        assertNull(HubVectorsTest.outOfBounds(kept));
        Case longer = new Case("t.6", "pointer", Map.of("max_length", BigInteger.ONE), "/a", null, null, null,
                List.of("a"), "/a");
        assertEquals("max_length", HubVectorsTest.outOfBounds(longer));
    }

    /** The reader's own spelling of a value, which its count and its text are checked against. */
    @Test
    void theReadersOwnSpellingIsTheReadmes() {
        assertEquals("/a~1b/~0", HubVectorsTest.spell(List.of("a/b", "~"), false));
        assertEquals("", HubVectorsTest.spell(List.of(), true));
        assertEquals("/%C3%A9/a%20b/~0", HubVectorsTest.spell(List.of("\u00E9", "a b", "~"), true));
        assertEquals("/%F0%9F%98%80", HubVectorsTest.spell(List.of("\uD83D\uDE00"), true));
        assertNull(HubVectorsTest.spell(List.of("a", "\uD800"), false));
    }

    private static final Case ACCEPTED = new Case("t.7", "pointer", null, "/a", null, null, null, List.of("a"), "/a");
    private static final Case REFUSED = new Case("t.8", "pointer", null, "a", null, null,
            new Refusal("START", 0, null, false), null, null);

    /** The differences one comparison of the runner gives, run over a fresh list. */
    private static List<String> differences(Consumer<List<String>> comparison) {
        List<String> differences = new ArrayList<>();
        comparison.accept(differences);
        return differences;
    }

    @Test
    void aCheckOfAReadSeesAnotherVerdict() {
        assertEquals(List.of(), differences(d -> HubVectorsTest.verdict("v", true, ACCEPTED, d)));
        assertFalse(differences(d -> HubVectorsTest.verdict("v", false, ACCEPTED, d)).isEmpty(), "false of a text read");
        assertEquals(List.of(), differences(d -> HubVectorsTest.verdict("v", false, REFUSED, d)));
        assertFalse(differences(d -> HubVectorsTest.verdict("v", true, REFUSED, d)).isEmpty(), "true of a refusal");
    }

    @Test
    void aTryReadSeesAnotherVerdictAndAnotherValue() {
        JsonPointer a = JsonPointer.of("a");
        assertEquals(List.of(), differences(d -> HubVectorsTest.present("p", Optional.of(a), ACCEPTED, d)));
        assertFalse(differences(d -> HubVectorsTest.present("p", Optional.empty(), ACCEPTED, d)).isEmpty(),
                "nothing of a text read");
        assertFalse(differences(d -> HubVectorsTest.present("p", Optional.of(JsonPointer.of("b")), ACCEPTED, d))
                .isEmpty(), "another pointer");
        assertFalse(differences(d -> HubVectorsTest.present("p", Optional.of(a), REFUSED, d)).isEmpty(),
                "a pointer of a refusal");
        assertEquals(List.of(), differences(d -> HubVectorsTest.tried("t", ACCEPTED, () -> Optional.of(List.of("a")),
                d)));
        assertFalse(differences(d -> HubVectorsTest.tried("t", ACCEPTED, () -> Optional.of(List.of("b")), d))
                .isEmpty(), "other tokens");
        assertFalse(differences(d -> HubVectorsTest.tried("t", ACCEPTED, Optional::empty, d)).isEmpty(),
                "nothing of a text read");
        assertFalse(differences(d -> HubVectorsTest.tried("t", REFUSED, () -> Optional.of(List.of("a")), d))
                .isEmpty(), "tokens of a refusal");
        assertFalse(differences(d -> HubVectorsTest.tried("t", REFUSED, () -> {
            throw new AssertionError("the refusal was called");
        }, d)).isEmpty(), "a try read that calls the refusal");
        assertEquals(List.of(), differences(d -> HubVectorsTest.tried("t", ACCEPTED, List.of("/a"),
                () -> Optional.of(List.of("/a")), d)));
        assertFalse(differences(d -> HubVectorsTest.tried("t", ACCEPTED, List.of("/a"),
                () -> Optional.of(List.of("a")), d)).isEmpty(), "another text than the one wanted");
    }

    /** The text a planted read through a caller's refusal is given, and the format it is of. */
    private static final String GIVEN = "a";
    private static final JsonPointerFormat TOLD = JsonPointerFormat.STANDARD;

    private static Told told(Refused refused, int from, int to) {
        return new Told(refused, GIVEN, from, to, TOLD);
    }

    /** A planted read through a caller's refusal of {@link #GIVEN} by {@link #TOLD}. */
    private static List<String> told(Case c, int to, HubVectorsTest.Call call) {
        return differences(d -> HubVectorsTest.functions("f", c, GIVEN, 0, 0, to, false, GIVEN, TOLD, null, call, d));
    }

    @Test
    void aReadThroughACallersRefusalSeesWhatTheRefusalIsHanded() {
        assertEquals(List.of(), told(ACCEPTED, 2, calls -> List.of("a")));
        assertFalse(told(ACCEPTED, 2, calls -> List.of("b")).isEmpty(), "other tokens");
        assertFalse(told(REFUSED, 1, calls -> List.of("a")).isEmpty(), "tokens of a refusal");
        Refused start = new Refused(Reason.START, 0, null, 0, 0);
        assertEquals(List.of(), told(REFUSED, 1, calls -> {
            throw told(start, 0, 1);
        }));
        assertFalse(told(REFUSED, 1, calls -> {
            throw told(start, 0, 2);
        }).isEmpty(), "another range handed");
        assertFalse(told(REFUSED, 1, calls -> {
            throw told(new Refused(Reason.ESCAPE, 0, null, 0, 0), 0, 1);
        }).isEmpty(), "another reason handed");
        assertFalse(told(REFUSED, 1, calls -> {
            calls[0]++;
            throw told(start, 0, 1);
        }).isEmpty(), "a token folded of a text refused");
        assertFalse(told(REFUSED, 1, calls -> {
            throw new Told(start, GIVEN, 0, 1, JsonPointerFormat.FRAGMENT);
        }).isEmpty(), "another format handed");
        assertFalse(told(REFUSED, 1, calls -> {
            throw new Told(start, new StringBuilder(GIVEN), 0, 1, TOLD);
        }).isEmpty(), "another text handed, of the same characters");
        List<String> started = List.of(HubVectorsTest.START, "a");
        assertEquals(List.of(), differences(d -> HubVectorsTest.functions("f", ACCEPTED, GIVEN, 0, 0, 2, false, GIVEN,
                TOLD, started, calls -> started, d)));
        assertFalse(differences(d -> HubVectorsTest.functions("f", ACCEPTED, GIVEN, 0, 0, 2, false, GIVEN, TOLD,
                started, calls -> List.of("a"), d)).isEmpty(), "a read from a start that folds without it");
        byte[] octets = {'/', (byte) 0xC3};
        assertTrue(HubVectorsTest.handed("/\u00C3", octets));
        assertFalse(HubVectorsTest.handed("/\u00C3\u0000", octets), "a view of another length");
        assertFalse(HubVectorsTest.handed("/C", octets), "a view of other characters");
        assertFalse(HubVectorsTest.handed(null, octets), "no view");
    }

    /** A fold handed the text a read must never hand it collects that it was, so that the read differs. */
    @Test
    void aFoldHandedAnotherTextThanTheOneReadSaysSo() {
        String text = "/a";
        assertEquals(List.of("a"), JsonPointerFormat.STANDARD.readValue("x/a", 1, 3, HubVectorsTest.collect(null,
                text)));
        assertEquals(List.of(HubVectorsTest.HANDED_OTHER, "a"), JsonPointerFormat.STANDARD.readValue(text,
                HubVectorsTest.collect(null, text)));
        int[] calls = new int[1];
        JsonPointerFormat.STANDARD.readValue(text, HubVectorsTest.collect(calls, null));
        assertEquals(1, calls[0]);
    }

    /** A recording buffer holds a read of a range to the range. */
    @Test
    void aRecordingSeesAReadOfAnotherTextOrOutsideItsRange() {
        List<String> d = new ArrayList<>();
        HubVectorsTest.Recording read = new HubVectorsTest.Recording("x/a~");
        JsonPointerFormat.STANDARD.readJsonPointer(read, 1, 3);
        read.judge("r", 1, 3, false, d);
        assertEquals(List.of(), d);
        HubVectorsTest.Recording idle = new HubVectorsTest.Recording("x/a~");
        idle.judge("r", 1, 3, false, d);
        assertFalse(d.isEmpty(), "a range never read");
        d.clear();
        idle.judge("r", 1, 3, true, d);
        assertEquals(List.of(), d, "a range never read, refused for its length");
        idle.judge("r", 1, 1, false, d);
        assertEquals(List.of(), d, "an empty range");
        HubVectorsTest.Recording outside = new HubVectorsTest.Recording("x/a~");
        JsonPointerFormat.STANDARD.tryReadJsonPointer(outside, 1, 4);
        outside.judge("r", 1, 3, false, d);
        assertFalse(d.isEmpty(), "a read past the range");
        d.clear();
        HubVectorsTest.Recording copied = new HubVectorsTest.Recording("x/a~");
        assertEquals("x/a~", copied.toString());
        copied.judge("r", 1, 3, false, d);
        assertFalse(d.isEmpty(), "the whole buffer copied");
        d.clear();
        HubVectorsTest.Recording sub = new HubVectorsTest.Recording("x/a~");
        sub.getChars(1, 3, new char[2], 0);
        assertEquals("/a", sub.subSequence(1, 3).toString());
        sub.judge("r", 1, 3, false, d);
        assertEquals(List.of(), d);
    }

    @Test
    void aQuestionOfAValueSeesAnotherAnswer() {
        assertEquals(List.of(), differences(d -> HubVectorsTest.same("q", "/a", "/a", d)));
        assertFalse(differences(d -> HubVectorsTest.same("q", "/a", "/b", d)).isEmpty(), "another answer");
        assertFalse(differences(d -> HubVectorsTest.same("q", List.of(JsonPointer.of("a")),
                List.of(JsonPointer.of("b")), d)).isEmpty(), "another pointer");
    }
}
