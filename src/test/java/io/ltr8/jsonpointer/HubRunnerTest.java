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
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

/**
 * The suite's runner, judged by answers planted in it: each answer a port could give wrongly gives a difference, and
 * the right one none. The suite passing shows a right port agrees with the runner; this shows the runner sees a wrong
 * one, comparison by comparison, which no tally of the runner's own can, since a comparison turned off still counts.
 * Each function the runner builds an expected answer with, and each tally it keeps, is held to its answer here too.
 */
class HubRunnerTest {

    private static final Answer LENGTH = Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, 5L, 3L);
    private static final Answer LONE = Answer.refused(Kind.UNWRITABLE, "LONE_SURROGATE", null, null, null);
    private static final Answer ESCAPE = Answer.refused(Kind.SYNTAX, "ESCAPE", 2, null, null);

    /** The differences of one write to a sink, judged against {@code expected}. */
    private static List<String> write(Answer expected, Consumer<StringBuilder> write) {
        List<String> differences = new ArrayList<>();
        new Judged(expected, differences).write("w", write);
        return differences;
    }

    /** The differences of one write into octets, judged against {@code expected}. */
    private static List<String> octets(Answer expected, ToIntFunction<byte[]> write) {
        List<String> differences = new ArrayList<>();
        new Judged(expected, differences).octets("o", 16, write);
        return differences;
    }

    private static List<String> check(Answer expected, boolean writable) {
        List<String> differences = new ArrayList<>();
        new Judged(expected, differences).check("c", writable);
        return differences;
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
        assertFalse(HubWrites.judged(length, List.of(), List::of).isEmpty(), "a count never compared");
        assertEquals(compared, HubWrites.comparedSince());
        assertEquals(List.of(), HubWrites.judged(length, List.of(), () -> {
            HubWrites.differs(2L, 2L);
            return List.of();
        }));
        assertEquals(compared + 1, HubWrites.comparedSince());
        assertEquals(judged + 2, HubWrites.judgedSince());
        Case accepted = new Case("t.2", "pointer", null, "/a", null, null, null, List.of("a"), "/a");
        assertFalse(HubWrites.judged(accepted, List.of("w"), List::of).isEmpty(), "an entry point not asked");
        assertEquals(List.of(), HubWrites.judged(accepted, List.of("w"), () -> {
            HubWrites.ask("w");
            return List.of();
        }));
        assertEquals(List.of(), HubWrites.judged(accepted, List.of("the format's w"), () -> {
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
        assertEquals(required.stream().map(name -> "fault of the reader: it asked no " + name).toList(), unasked);
        assertEquals(List.of(), HubVectorsTest.judge(accepted));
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

    private static Told told(Refused refused, int from, int to) {
        return new Told(refused, from, to);
    }

    @Test
    void aReadThroughACallersRefusalSeesWhatTheRefusalIsHanded() {
        assertEquals(List.of(), differences(d -> HubVectorsTest.functions("f", ACCEPTED, "/a", 0, 0, 2, false,
                calls -> List.of("a"), d)));
        assertFalse(differences(d -> HubVectorsTest.functions("f", ACCEPTED, "/a", 0, 0, 2, false,
                calls -> List.of("b"), d)).isEmpty(), "other tokens");
        assertFalse(differences(d -> HubVectorsTest.functions("f", REFUSED, "a", 0, 0, 1, false,
                calls -> List.of("a"), d)).isEmpty(), "tokens of a refusal");
        Refused start = new Refused(Reason.START, 0, null, 0, 0);
        assertEquals(List.of(), differences(d -> HubVectorsTest.functions("f", REFUSED, "a", 0, 0, 1, false,
                calls -> {
                    throw told(start, 0, 1);
                }, d)));
        assertFalse(differences(d -> HubVectorsTest.functions("f", REFUSED, "a", 0, 0, 1, false, calls -> {
            throw told(start, 0, 2);
        }, d)).isEmpty(), "another range handed");
        assertFalse(differences(d -> HubVectorsTest.functions("f", REFUSED, "a", 0, 0, 1, false, calls -> {
            throw told(new Refused(Reason.ESCAPE, 0, null, 0, 0), 0, 1);
        }, d)).isEmpty(), "another reason handed");
        assertFalse(differences(d -> HubVectorsTest.functions("f", REFUSED, "a", 0, 0, 1, false, calls -> {
            calls[0]++;
            throw told(start, 0, 1);
        }, d)).isEmpty(), "a token folded of a text refused");
    }

    @Test
    void aQuestionOfAValueSeesAnotherAnswer() {
        assertEquals(List.of(), differences(d -> HubVectorsTest.same("q", "/a", "/a", d)));
        assertFalse(differences(d -> HubVectorsTest.same("q", "/a", "/b", d)).isEmpty(), "another answer");
        assertFalse(differences(d -> HubVectorsTest.same("q", List.of(JsonPointer.of("a")),
                List.of(JsonPointer.of("b")), d)).isEmpty(), "another pointer");
    }
}
