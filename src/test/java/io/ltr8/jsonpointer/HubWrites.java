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

import io.ltr8.jsonpointer.JsonPointerConstraintException.Constraint;
import io.ltr8.jsonpointer.JsonPointerSyntaxException.Reason;
import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Refusal;
import java.nio.charset.StandardCharsets;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * A write as the suite's runner judges it, by the contract's rule of a write and its kind of a write's refusal: what
 * it appended, or the kind of its refusal, its reason or constraint, and a length's count and bound. A write is asked
 * through the library's own refusal, which throws its exceptions, and through a caller's, {@link Answering}, which
 * answers what it is handed; each gives the case's one answer. It also holds the runner's tallies: of each case, the
 * entry points asked and the counts compared; of the suite, the cases judged, the counts compared and the spellings out
 * of bounds met, each of which the runner holds to its figure at the pin.
 */
final class HubWrites {

    /** What a sink holds before a write, which a refused write leaves as it was. */
    static final String BEFORE = "ab";
    /** Where a write into a {@code byte[]} begins, after octets it must leave alone. */
    static final int AT = 3;
    /** What a destination of octets holds before a write, and holds where the write wrote nothing. */
    private static final byte UNWRITTEN = '#';

    /**
     * The kinds of a write's refusal: a writer's reason with the refusal for a value the form cannot write, a reason of
     * a read with the syntax refusal, and a constraint with the constraint refusal. No refusal of this library is a
     * limit.
     */
    enum Kind { UNWRITABLE, SYNTAX, CONSTRAINT }

    /**
     * What one write answered: the text it appended, or a refusal of a kind, named, with the index of a syntax refusal
     * of a write of a text, and the count of a length and the figure the length was held to, its bound.
     */
    record Answer(String text, Kind kind, String name, Integer index, Long count, Long bound) {

        static Answer written(String text) {
            return new Answer(Objects.requireNonNull(text, "text"), null, null, null, null, null);
        }

        static Answer refused(Kind kind, String name, Integer index, Long count, Long bound) {
            return new Answer(null, kind, name, index, count, bound);
        }

        boolean isWritten() {
            return text != null;
        }

        /**
         * This answer with the bound a refusal for a length is held to by a case of {@code format} under
         * {@code options}, as the contract's A refusal's figures gives it: the option the constraint names as set, or
         * its default; any other answer as it is.
         */
        Answer bounded(String format, Map<String, Object> options) {
            if (text != null || !LENGTH_NAMES.contains(name)) {
                return this;
            }
            return refused(kind, name, index, count, figure(format, options, name.toLowerCase(Locale.ROOT)));
        }

        @Override
        public String toString() {
            return text != null ? HubSuite.show(text) : kind.name().toLowerCase(Locale.ROOT) + " " + name
                    + (index == null ? "" : " at " + index) + (count == null ? "" : " of the count " + count)
                    + (bound == null ? "" : " and the bound " + bound);
        }
    }

    /** The constraints of a length, as the port names them. */
    private static final Set<String> LENGTH_NAMES = Set.of("MIN_LENGTH", "MAX_LENGTH");

    /** Thrown by a caller's refusal of the runner, holding what it was handed as an answer. */
    static final class Answered extends RuntimeException {
        final Answer answer;

        Answered(Answer answer) {
            super(null, null, false, false);
            this.answer = answer;
        }
    }

    private HubWrites() {
    }

    /**
     * The figure a length is held to by a case of {@code format} under {@code options}: the option as the case sets
     * it, or the default the hub's README states, 0 for {@code min_length} and for {@code max_length} 1,024 of a
     * pointer's text and 8,192 of a fragment.
     */
    static long figure(String format, Map<String, Object> options, String constraint) {
        Object option = options == null ? null : options.get(constraint);
        if (option != null) {
            return HubSuite.longValue(option);
        }
        return constraint.equals("min_length") ? 0 : format.equals("fragment") ? 8_192 : 1_024;
    }

    /**
     * The answer the contract asks of a write refused as {@code refused} states, of a format whose writer's reasons are
     * {@code writers}: a writer's reason is given as a value the form cannot write; any other reason with the syntax
     * refusal, at {@code index} where the write is of a text; a constraint, named in upper case as the port names it,
     * with the constraint refusal and the case's count. A length's bound is {@link Answer#bounded}'s to add.
     */
    static Answer expected(Refusal refused, Set<String> writers, Integer index) {
        if (refused.reason() != null) {
            boolean writer = writers.contains(refused.reason());
            return Answer.refused(writer ? Kind.UNWRITABLE : Kind.SYNTAX, refused.reason(), writer ? null : index,
                    null, null);
        }
        return Answer.refused(Kind.CONSTRAINT, refused.constraint().toUpperCase(Locale.ROOT), null, refused.count(),
                null);
    }

    /**
     * The writes asked of one value, each judged as it is asked against the one answer expected: its text, or its
     * refusal's kind, name, and the index, count and bound where the expected answer holds one. Each entry point asked
     * is told to the case's tally ({@link #ask}), which the case is held to ({@link #judged}).
     */
    static final class Judged {
        final Answer expected;
        final List<String> differences;
        /** The caller's refusal of the format the writes are asked of, or null where it is the library's own. */
        final Answering answering;

        Judged(Answer expected, List<String> differences) {
            this(expected, differences, null);
        }

        /**
         * A judgement of the writes of one pass: of the library's own refusal where {@code answering} is null, and
         * otherwise of the format that {@code answering} is built into. A write of the one pass refused as the other's
         * would be is a fault of the reader: a pass asked of the other's format, which no answer tells apart where the
         * two refusals agree.
         */
        Judged(Answer expected, List<String> differences, Answering answering) {
            this.expected = expected;
            this.differences = differences;
            this.answering = answering;
            // A refusal for a length is held to a bound, the contract's A refusal's figures: an expected one without
            // it is a runner that forgot to bound it.
            if (!expected.isWritten() && LENGTH_NAMES.contains(expected.name()) && expected.bound() == null) {
                differences.add("fault of the reader: it expects " + expected + " with no bound");
            }
        }

        /** A write to a sink that holds {@link #BEFORE}. */
        void write(String name, Consumer<StringBuilder> write) {
            ask(name);
            StringBuilder sink = new StringBuilder(BEFORE);
            Answer answer = refusal(name, caught(() -> write.accept(sink)));
            if (answer == null) {
                answer = sink.toString().startsWith(BEFORE) ? Answer.written(sink.substring(BEFORE.length()))
                        : Answer.written("the sink's own text changed: " + sink);
            } else if (!sink.toString().equals(BEFORE)) {
                differences.add(name + " refused, " + answer + ", and appended " + HubSuite.show(sink.toString()));
            }
            judge(name, answer);
        }

        /**
         * A write into a {@code byte[]} of {@code size} octets at {@link #AT}, answering the index after it, whose
         * octets are the text's UTF-8.
         */
        void octets(String name, int size, ToIntFunction<byte[]> write) {
            ask(name);
            byte[] destination = new byte[size];
            Arrays.fill(destination, UNWRITTEN);
            int[] end = {-1};
            Answer answer = refusal(name, caught(() -> end[0] = write.applyAsInt(destination)));
            if (answer == null) {
                if (end[0] < AT || end[0] > size) {
                    differences.add(name + " answered the end " + end[0] + ", outside its destination");
                    return;
                }
                answer = Answer.written(new String(destination, AT, end[0] - AT, StandardCharsets.UTF_8));
                for (int i = 0; i < destination.length; i++) {
                    if ((i < AT || i >= end[0]) && destination[i] != UNWRITTEN) {
                        differences.add(name + " wrote outside the text it answered, at " + i);
                        break;
                    }
                }
            } else {
                for (byte b : destination) {
                    if (b != UNWRITTEN) {
                        differences.add(name + " refused, " + answer + ", and wrote into the destination");
                        break;
                    }
                }
            }
            judge(name, answer);
        }

        /**
         * The refusal of {@code caught}, held to this pass: through a caller's refusal, an {@link Answered}; through the
         * library's own, its exception.
         */
        private Answer refusal(String name, Caught caught) {
            if (caught.answer() != null && caught.answered() != (answering != null)) {
                differences.add(answering != null
                        ? name + " refused with the library's exception, and not through the caller's refusal"
                        : "fault of the reader: " + name + ", of the library's refusal, was refused through a caller's");
            }
            return caught.answer();
        }

        /**
         * That a write of {@code tokens} read the list it was handed: a write that never read it was asked of another
         * value, which no answer tells apart where the two writes agree.
         */
        void read(String name, Listed tokens) {
            if (!tokens.read) {
                differences.add("fault of the reader: " + name + " never read the tokens it was handed");
            }
        }

        /**
         * That the caller's refusal, where this pass has one and its {@code syntax} was called, was handed
         * {@code text}, the very text the write was given.
         */
        void handed(String name, CharSequence text) {
            if (answering != null && answering.handed != null && answering.handed != text) {
                differences.add(name + " handed its refusal's syntax another text than the one it was given");
            }
            if (answering != null) {
                answering.handed = null;
            }
        }

        /** The check of a write, true exactly where the write succeeds. */
        void check(String name, boolean writable) {
            ask(name);
            if (writable != expected.isWritten()) {
                differences.add(HubSuite.differs(name, expected.isWritten(), writable));
            }
        }

        private void judge(String name, Answer answer) {
            if (expected.isWritten()) {
                if (!answer.isWritten()) {
                    differences.add(name + " refused, " + answer + ", expected " + expected);
                } else if (!answer.text().equals(expected.text())) {
                    differences.add(HubSuite.differs(name, expected.text(), answer.text()));
                }
            } else if (answer.isWritten()) {
                differences.add(name + " wrote " + answer + ", expected " + expected);
            } else if (answer.kind() != expected.kind() || !answer.name().equals(expected.name())
                    || expected.index() != null && !expected.index().equals(answer.index())
                    || expected.count() != null && differs(expected.count(), answer.count())
                    || expected.bound() != null && !expected.bound().equals(answer.bound())) {
                differences.add(name + " refused, " + answer + ", expected " + expected);
            }
        }
    }

    /** What the runner holds of one case as it judges it. */
    private static final class Tally {
        String whose = "";
        int compared;
        final Set<String> asked = new LinkedHashSet<>();
    }

    private static final ThreadLocal<Tally> CASE = ThreadLocal.withInitial(Tally::new);
    private static final AtomicInteger JUDGED = new AtomicInteger();
    private static final AtomicInteger COMPARED = new AtomicInteger();
    private static final AtomicInteger OUT_OF_BOUNDS = new AtomicInteger();

    /** Names the entry points asked from here on in the case, {@code whose} before each: the format's or the constant's. */
    static void whose(String whose) {
        CASE.get().whose = whose;
    }

    /** Tells the case's tally that {@code name} was asked, under the name the last {@link #whose} gave. */
    static void ask(String name) {
        Tally tally = CASE.get();
        tally.asked.add(tally.whose + name);
    }

    /**
     * Whether a refusal's count is other than the case's, counting the comparison, so that a case that states a
     * count is seen to have had it compared ({@link #judged}).
     */
    static boolean differs(Long expected, Long actual) {
        CASE.get().compared++;
        return !expected.equals(actual);
    }

    /** Tells the suite's tally that a case is a spelling out of bounds, as the contract names one. */
    static void outOfBounds() {
        OUT_OF_BOUNDS.incrementAndGet();
    }

    /** Begins the suite's tallies. */
    static void beginSuite() {
        JUDGED.set(0);
        COMPARED.set(0);
        OUT_OF_BOUNDS.set(0);
    }

    /** The cases judged through {@link #judged} since {@link #beginSuite}: every case run, or a self-check is lost. */
    static int judgedSince() {
        return JUDGED.get();
    }

    /** The cases since {@link #beginSuite} that state a count and had it compared. */
    static int comparedSince() {
        return COMPARED.get();
    }

    /** The spellings out of bounds met since {@link #beginSuite}. */
    static int outOfBoundsSince() {
        return OUT_OF_BOUNDS.get();
    }

    /**
     * A case's judgement with the reader's own faults added: a refusal that states a count whose count no entry point
     * compared; each of {@code required}, the entry points the port has for the case, that no question asked; and each
     * of the format's entry points asked other than as often as {@code entries}, the case's shape, asks it, which a
     * call swapped for a sibling breaks ({@link Entries}).
     */
    static List<String> judged(Case c, List<String> required, Map<String, Integer> entries,
                               Supplier<List<String>> judge) {
        JUDGED.incrementAndGet();
        CASE.set(new Tally());
        Entries.begin();
        List<String> differences;
        Map<String, Integer> asked;
        try {
            differences = new ArrayList<>(judge.get());
        } finally {
            asked = Entries.end();
        }
        Set<String> names = new TreeSet<>(entries.keySet());
        names.addAll(asked.keySet());
        for (String name : names) {
            int shaped = entries.getOrDefault(name, 0);
            int called = asked.getOrDefault(name, 0);
            if (shaped != called) {
                differences.add("fault of the reader: it asked " + name + " " + called + " times, where the case's"
                        + " shape asks it " + shaped);
            }
        }
        Tally tally = CASE.get();
        Refusal refused = c.refused();
        if (refused != null && refused.count() != null) {
            if (tally.compared == 0) {
                differences.add("fault of the reader: it compared no count");
            } else {
                COMPARED.incrementAndGet();
            }
        }
        for (String name : required) {
            if (!tally.asked.contains(name)) {
                differences.add("fault of the reader: it asked no " + name);
            }
        }
        return differences;
    }

    /**
     * What {@code write} was refused for, by the library's exception or by a caller's refusal of {@link Answering},
     * or null where it wrote. Anything else it throws is the case's failure, and is thrown.
     */
    static Answer answer(Runnable write) {
        return caught(write).answer();
    }

    /** A write's refusal, or null where it wrote, and whether a caller's refusal answered it. */
    record Caught(Answer answer, boolean answered) {
    }

    /** What {@link #answer} gives of {@code write}, and whether it came through a caller's refusal. */
    static Caught caught(Runnable write) {
        try {
            write.run();
            return new Caught(null, false);
        } catch (Answered e) {
            return new Caught(e.answer, true);
        } catch (JsonPointerTextException e) {
            return new Caught(Answer.refused(Kind.UNWRITABLE, e.reason().name(), null, null, null), false);
        } catch (JsonPointerSyntaxException e) {
            return new Caught(Answer.refused(Kind.SYNTAX, e.reason().name(), e.index(), null, null), false);
        } catch (JsonPointerConstraintException e) {
            return new Caught(Answer.refused(Kind.CONSTRAINT, e.constraint().name(), null, e.count(), e.bound()),
                    false);
        }
    }

    /**
     * A caller's tokens that note whether they were read: the library reads a list through its {@code toArray}, and
     * so through {@link #get}, whatever the list.
     */
    static final class Listed extends AbstractList<CharSequence> {
        private final List<String> tokens;
        boolean read;

        Listed(List<String> tokens) {
            this.tokens = tokens;
        }

        @Override
        public CharSequence get(int index) {
            read = true;
            return tokens.get(index);
        }

        @Override
        public int size() {
            return tokens.size();
        }

        @Override
        public <T> T[] toArray(T[] into) {
            read = true;
            return super.toArray(into);
        }
    }

    /**
     * A caller's write refusal: each method answers, as an {@link Answered}, the kind it is and what it is handed. It
     * is told the format it is built into, and answers a refusal no case states where it is handed another.
     */
    static final class Answering implements JsonPointerFormat.WriteRefusal {
        /** The format this refusal is built into. */
        JsonPointerFormat format;
        /** The text its {@code syntax} was last handed, which {@link Judged#handed} reads and clears. */
        CharSequence handed;

        /** A format of {@code builder}'s options with a new caller's refusal, which is told the format. */
        static JsonPointerFormat format(JsonPointerFormat.Builder builder) {
            return of(builder).format;
        }

        /** A new caller's refusal, built into a format of {@code builder}'s options, which it is told. */
        static Answering of(JsonPointerFormat.Builder builder) {
            Answering refusal = new Answering();
            refusal.format = builder.writeRefusal(refusal).build();
            return refusal;
        }

        private RuntimeException answered(JsonPointerFormat handed, Answer answer) {
            return new Answered(handed == format ? answer
                    : Answer.refused(answer.kind(), "handed another format than its own", null, null, null));
        }

        @Override
        public RuntimeException syntax(CharSequence text, JsonPointerFormat format, Reason reason, int index) {
            handed = text;
            return answered(format, Answer.refused(Kind.SYNTAX, reason.name(), index, null, null));
        }

        @Override
        public RuntimeException length(JsonPointerFormat format, Constraint constraint, long count, long bound) {
            return answered(format, Answer.refused(Kind.CONSTRAINT, constraint.name(), null, count, bound));
        }

        @Override
        public RuntimeException unwritable(JsonPointerFormat format, JsonPointerTextException.Reason reason) {
            return answered(format, Answer.refused(Kind.UNWRITABLE, reason.name(), null, null, null));
        }
    }

    /** The code points of {@code text}. */
    static long codePoints(String text) {
        return text.codePointCount(0, text.length());
    }
}
