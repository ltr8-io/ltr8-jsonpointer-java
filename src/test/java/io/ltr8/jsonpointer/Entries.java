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

import io.ltr8.jsonpointer.HubVectorsTest.Refused;
import io.ltr8.jsonpointer.HubVectorsTest.Told;
import io.ltr8.jsonpointer.HubWrites.Answer;
import io.ltr8.jsonpointer.HubWrites.Answered;
import io.ltr8.jsonpointer.HubWrites.Kind;
import io.ltr8.jsonpointer.JsonPointerSyntaxException.Reason;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Supplier;

/**
 * Every read, write and check of a {@link JsonPointerFormat}, one method for each, of the same parameters after the
 * format, through which the runner asks a format. Each method tells its own name, the signature of the format's method
 * it calls, to the case being judged and to the suite's count of it as it is called. A call swapped for a sibling
 * tells the sibling's name, so the case's count of each name parts from what its shape asks ({@link HubWrites#judged}),
 * and the suite's from its figure at the pin.
 *
 * <p>A test may plant one entry point wrong ({@link #plant}): its value, by a token, a character or an octet more, or
 * a check turned over; or its refusal, by its index or its count one more, a writer's reason turned into a reason of a
 * read, or a quiet read's refusal turned into an answer. The runner must see each.
 */
final class Entries {

    /** The names of every entry point: the signature of each of the format's public reads, writes and checks. */
    static final List<String> NAMES = List.of(
            "readJsonPointer(CharSequence)", "readJsonPointer(CharSequence, int, int)", "readJsonPointer(byte[], int, int)",
            "tryReadJsonPointer(CharSequence)", "tryReadJsonPointer(CharSequence, int, int)",
            "tryReadJsonPointer(byte[], int, int)",
            "readValue(CharSequence, JsonPointerValue)", "readValue(CharSequence, int, int, JsonPointerValue)",
            "readValue(byte[], int, int, JsonPointerValue)", "readValue(CharSequence, Object, JsonPointerValue)",
            "readValue(CharSequence, int, int, Object, JsonPointerValue)",
            "readValue(byte[], int, int, Object, JsonPointerValue)",
            "tryReadValue(CharSequence, JsonPointerValue)", "tryReadValue(CharSequence, int, int, JsonPointerValue)",
            "tryReadValue(byte[], int, int, JsonPointerValue)", "tryReadValue(CharSequence, Object, JsonPointerValue)",
            "tryReadValue(CharSequence, int, int, Object, JsonPointerValue)",
            "tryReadValue(byte[], int, int, Object, JsonPointerValue)",
            "readString(CharSequence)", "readString(CharSequence, int, int)", "readString(byte[], int, int)",
            "tryReadString(CharSequence)", "tryReadString(CharSequence, int, int)", "tryReadString(byte[], int, int)",
            "isValid(CharSequence)", "isValid(CharSequence, int, int)", "isValid(byte[], int, int)",
            "write(StringBuilder, JsonPointer)", "write(StringBuilder, List)", "write(StringBuilder, String)",
            "write(byte[], int, JsonPointer)",
            "isWritable(CharSequence)", "isWritable(JsonPointer)", "isWritable(List)");

    /** Which entry point a test plants wrong, and whether its value or its refusal. */
    record Plant(String name, boolean refusal) {
    }

    /** What a planted value adds: a token, a character or an octet. */
    static final String WRONG = "A";

    private static Plant plant;
    private static final ThreadLocal<Map<String, Integer>> CASE = new ThreadLocal<>();
    private static final Map<String, Integer> COUNTED = new TreeMap<>();

    private Entries() {
    }

    /** Plants {@code plant}, or none where it is null, for the entry points asked from now on. */
    static void plant(Plant plant) {
        Entries.plant = plant;
    }

    /** Begins a case, whose entry points asked are counted until {@link #end}. */
    static void begin() {
        CASE.set(new TreeMap<>());
    }

    /** Ends the case {@link #begin} began, answering how often each entry point was asked in it. */
    static Map<String, Integer> end() {
        Map<String, Integer> asked = CASE.get();
        CASE.remove();
        return asked == null ? Map.of() : asked;
    }

    /** How often each entry point was asked since {@link #reset}. */
    static synchronized Map<String, Integer> counted() {
        return Map.copyOf(COUNTED);
    }

    static synchronized void reset() {
        COUNTED.clear();
    }

    private static synchronized void told(String name) {
        if (!NAMES.contains(name)) {
            throw new IllegalStateException("fault of the reader: no entry point " + name);
        }
        COUNTED.merge(name, 1, Integer::sum);
        Map<String, Integer> asked = CASE.get();
        if (asked != null) {
            asked.merge(name, 1, Integer::sum);
        }
    }

    private static boolean planted(String name, boolean refusal) {
        return plant != null && plant.name().equals(name) && plant.refusal() == refusal;
    }

    /** {@code call} under {@code name}, its refusal made wrong where that is planted. */
    private static <T> T call(String name, Supplier<T> call) {
        told(name);
        try {
            return call.get();
        } catch (RuntimeException e) {
            throw planted(name, true) ? wrong(e) : e;
        }
    }

    /** A refusal other than {@code e} in one part. */
    private static RuntimeException wrong(RuntimeException e) {
        return switch (e) {
            case JsonPointerConstraintException c -> new JsonPointerConstraintException(c.constraint(), c.bound(),
                    c.count() + 1);
            case JsonPointerSyntaxException s -> new JsonPointerSyntaxException(s.reason(), s.index() + 1);
            case JsonPointerTextException t -> new JsonPointerSyntaxException(Reason.START, 0);
            case Answered a -> new Answered(wrong(a.answer));
            case Told t -> new Told(t.refused.constraint() != null
                    ? new Refused(null, 0, t.refused.constraint(), t.refused.count() + 1, t.refused.bound())
                    : new Refused(t.refused.reason(), t.refused.index() + 1, null, 0, 0), t.text, t.from, t.to,
                    t.format);
            default -> e;
        };
    }

    private static Answer wrong(Answer was) {
        return switch (was.kind()) {
            case CONSTRAINT -> Answer.refused(Kind.CONSTRAINT, was.name(), null, was.count() + 1, was.bound());
            case UNWRITABLE -> Answer.refused(Kind.SYNTAX, "START", 0, null, null);
            case SYNTAX -> Answer.refused(Kind.SYNTAX, was.name(), was.index() + 1, null, null);
        };
    }

    private static JsonPointer pointer(String name, JsonPointer read) {
        return planted(name, false) ? read.child(WRONG) : read;
    }

    private static List<String> tokens(String name, List<String> read) {
        if (!planted(name, false)) {
            return read;
        }
        List<String> wrong = new ArrayList<>(read);
        wrong.add(WRONG);
        return wrong;
    }

    private static String text(String name, String read) {
        return planted(name, false) ? read + WRONG : read;
    }

    private static boolean check(String name, boolean answer) {
        return planted(name, !answer) ? !answer : answer;
    }

    private static Optional<JsonPointer> quietPointer(String name, Optional<JsonPointer> read) {
        return read.isPresent() ? read.map(p -> pointer(name, p))
                : planted(name, true) ? Optional.of(JsonPointer.of(WRONG)) : read;
    }

    private static Optional<List<String>> quietTokens(String name, Optional<List<String>> read) {
        return read.isPresent() ? read.map(t -> tokens(name, t))
                : planted(name, true) ? Optional.of(List.of(WRONG)) : read;
    }

    private static Optional<String> quietText(String name, Optional<String> read) {
        return read.isPresent() ? read.map(t -> text(name, t)) : planted(name, true) ? Optional.of(WRONG) : read;
    }

    private static void written(String name, StringBuilder sink) {
        if (planted(name, false)) {
            sink.append(WRONG);
        }
    }

    // ---- The entry points, one for each of the format's ----

    static JsonPointer readJsonPointer(JsonPointerFormat f, CharSequence text) {
        String n = "readJsonPointer(CharSequence)";
        return pointer(n, call(n, () -> f.readJsonPointer(text)));
    }

    static JsonPointer readJsonPointer(JsonPointerFormat f, CharSequence text, int from, int to) {
        String n = "readJsonPointer(CharSequence, int, int)";
        return pointer(n, call(n, () -> f.readJsonPointer(text, from, to)));
    }

    static JsonPointer readJsonPointer(JsonPointerFormat f, byte[] text, int from, int to) {
        String n = "readJsonPointer(byte[], int, int)";
        return pointer(n, call(n, () -> f.readJsonPointer(text, from, to)));
    }

    static Optional<JsonPointer> tryReadJsonPointer(JsonPointerFormat f, CharSequence text) {
        String n = "tryReadJsonPointer(CharSequence)";
        return quietPointer(n, call(n, () -> f.tryReadJsonPointer(text)));
    }

    static Optional<JsonPointer> tryReadJsonPointer(JsonPointerFormat f, CharSequence text, int from, int to) {
        String n = "tryReadJsonPointer(CharSequence, int, int)";
        return quietPointer(n, call(n, () -> f.tryReadJsonPointer(text, from, to)));
    }

    static Optional<JsonPointer> tryReadJsonPointer(JsonPointerFormat f, byte[] text, int from, int to) {
        String n = "tryReadJsonPointer(byte[], int, int)";
        return quietPointer(n, call(n, () -> f.tryReadJsonPointer(text, from, to)));
    }

    static List<String> readValue(JsonPointerFormat f, CharSequence text, JsonPointerValue<List<String>> value) {
        String n = "readValue(CharSequence, JsonPointerValue)";
        return tokens(n, call(n, () -> f.readValue(text, value)));
    }

    static List<String> readValue(JsonPointerFormat f, CharSequence text, int from, int to,
                                  JsonPointerValue<List<String>> value) {
        String n = "readValue(CharSequence, int, int, JsonPointerValue)";
        return tokens(n, call(n, () -> f.readValue(text, from, to, value)));
    }

    static List<String> readValue(JsonPointerFormat f, byte[] text, int from, int to,
                                  JsonPointerValue<List<String>> value) {
        String n = "readValue(byte[], int, int, JsonPointerValue)";
        return tokens(n, call(n, () -> f.readValue(text, from, to, value)));
    }

    static List<String> readValue(JsonPointerFormat f, CharSequence text, List<String> start,
                                  JsonPointerValue<List<String>> value) {
        String n = "readValue(CharSequence, Object, JsonPointerValue)";
        return tokens(n, call(n, () -> f.readValue(text, start, value)));
    }

    static List<String> readValue(JsonPointerFormat f, CharSequence text, int from, int to, List<String> start,
                                  JsonPointerValue<List<String>> value) {
        String n = "readValue(CharSequence, int, int, Object, JsonPointerValue)";
        return tokens(n, call(n, () -> f.readValue(text, from, to, start, value)));
    }

    static List<String> readValue(JsonPointerFormat f, byte[] text, int from, int to, List<String> start,
                                  JsonPointerValue<List<String>> value) {
        String n = "readValue(byte[], int, int, Object, JsonPointerValue)";
        return tokens(n, call(n, () -> f.readValue(text, from, to, start, value)));
    }

    static Optional<List<String>> tryReadValue(JsonPointerFormat f, CharSequence text,
                                               JsonPointerValue<List<String>> value) {
        String n = "tryReadValue(CharSequence, JsonPointerValue)";
        return quietTokens(n, call(n, () -> f.tryReadValue(text, value)));
    }

    static Optional<List<String>> tryReadValue(JsonPointerFormat f, CharSequence text, int from, int to,
                                               JsonPointerValue<List<String>> value) {
        String n = "tryReadValue(CharSequence, int, int, JsonPointerValue)";
        return quietTokens(n, call(n, () -> f.tryReadValue(text, from, to, value)));
    }

    static Optional<List<String>> tryReadValue(JsonPointerFormat f, byte[] text, int from, int to,
                                               JsonPointerValue<List<String>> value) {
        String n = "tryReadValue(byte[], int, int, JsonPointerValue)";
        return quietTokens(n, call(n, () -> f.tryReadValue(text, from, to, value)));
    }

    static Optional<List<String>> tryReadValue(JsonPointerFormat f, CharSequence text, List<String> start,
                                               JsonPointerValue<List<String>> value) {
        String n = "tryReadValue(CharSequence, Object, JsonPointerValue)";
        return quietTokens(n, call(n, () -> f.tryReadValue(text, start, value)));
    }

    static Optional<List<String>> tryReadValue(JsonPointerFormat f, CharSequence text, int from, int to,
                                               List<String> start, JsonPointerValue<List<String>> value) {
        String n = "tryReadValue(CharSequence, int, int, Object, JsonPointerValue)";
        return quietTokens(n, call(n, () -> f.tryReadValue(text, from, to, start, value)));
    }

    static Optional<List<String>> tryReadValue(JsonPointerFormat f, byte[] text, int from, int to,
                                               List<String> start, JsonPointerValue<List<String>> value) {
        String n = "tryReadValue(byte[], int, int, Object, JsonPointerValue)";
        return quietTokens(n, call(n, () -> f.tryReadValue(text, from, to, start, value)));
    }

    static String readString(JsonPointerFormat f, CharSequence text) {
        String n = "readString(CharSequence)";
        return text(n, call(n, () -> f.readString(text)));
    }

    static String readString(JsonPointerFormat f, CharSequence text, int from, int to) {
        String n = "readString(CharSequence, int, int)";
        return text(n, call(n, () -> f.readString(text, from, to)));
    }

    static String readString(JsonPointerFormat f, byte[] text, int from, int to) {
        String n = "readString(byte[], int, int)";
        return text(n, call(n, () -> f.readString(text, from, to)));
    }

    static Optional<String> tryReadString(JsonPointerFormat f, CharSequence text) {
        String n = "tryReadString(CharSequence)";
        return quietText(n, call(n, () -> f.tryReadString(text)));
    }

    static Optional<String> tryReadString(JsonPointerFormat f, CharSequence text, int from, int to) {
        String n = "tryReadString(CharSequence, int, int)";
        return quietText(n, call(n, () -> f.tryReadString(text, from, to)));
    }

    static Optional<String> tryReadString(JsonPointerFormat f, byte[] text, int from, int to) {
        String n = "tryReadString(byte[], int, int)";
        return quietText(n, call(n, () -> f.tryReadString(text, from, to)));
    }

    static boolean isValid(JsonPointerFormat f, CharSequence text) {
        String n = "isValid(CharSequence)";
        return check(n, call(n, () -> f.isValid(text)));
    }

    static boolean isValid(JsonPointerFormat f, CharSequence text, int from, int to) {
        String n = "isValid(CharSequence, int, int)";
        return check(n, call(n, () -> f.isValid(text, from, to)));
    }

    static boolean isValid(JsonPointerFormat f, byte[] text, int from, int to) {
        String n = "isValid(byte[], int, int)";
        return check(n, call(n, () -> f.isValid(text, from, to)));
    }

    static void write(JsonPointerFormat f, StringBuilder sink, JsonPointer pointer) {
        String n = "write(StringBuilder, JsonPointer)";
        call(n, () -> {
            f.write(sink, pointer);
            return null;
        });
        written(n, sink);
    }

    static void write(JsonPointerFormat f, StringBuilder sink, List<? extends CharSequence> tokens) {
        String n = "write(StringBuilder, List)";
        call(n, () -> {
            f.write(sink, tokens);
            return null;
        });
        written(n, sink);
    }

    static void write(JsonPointerFormat f, StringBuilder sink, String text) {
        String n = "write(StringBuilder, String)";
        call(n, () -> {
            f.write(sink, text);
            return null;
        });
        written(n, sink);
    }

    static int write(JsonPointerFormat f, byte[] destination, int offset, JsonPointer pointer) {
        String n = "write(byte[], int, JsonPointer)";
        int end = call(n, () -> f.write(destination, offset, pointer));
        if (planted(n, false)) {
            destination[end] = (byte) WRONG.charAt(0);
            return end + 1;
        }
        return end;
    }

    static boolean isWritable(JsonPointerFormat f, CharSequence text) {
        String n = "isWritable(CharSequence)";
        return check(n, call(n, () -> f.isWritable(text)));
    }

    static boolean isWritable(JsonPointerFormat f, JsonPointer pointer) {
        String n = "isWritable(JsonPointer)";
        return check(n, call(n, () -> f.isWritable(pointer)));
    }

    static boolean isWritable(JsonPointerFormat f, List<? extends CharSequence> tokens) {
        String n = "isWritable(List)";
        return check(n, call(n, () -> f.isWritable(tokens)));
    }
}
