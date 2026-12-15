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
import io.ltr8.unicode.units.CodePoints;
import io.ltr8.unicode.units.Quote;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Optional;

/**
 * A parser of JSON Pointers in one form, with a limit on the length of the text it takes: of the pointer's text from
 * {@link JsonPointer#parser()}, and of a URI fragment identifier from {@link JsonPointer#fragmentParser()}. Its reads
 * are {@link JsonPointer}'s {@code parse} and {@code parseFragment}, {@code tryParse}, {@code isValid} and
 * {@code reader}, which are the reads of a parser of the defaults. Immutable, and safe to share between threads.
 *
 * <p>The length of a text is its code points, as it is written: a {@code ~0} is two and a {@code %C3%A9} six, a
 * character beyond U+FFFF one and a surrogate that is not half of a pair one. Of octets it is the code points they
 * decode to, each maximal subpart of an ill-formed sequence one. A range is held to its own length.
 *
 * <table>
 * <caption>The limits of each form, in code points</caption>
 * <tr><th></th><th>{@code maxLength} by default</th><th>The greatest {@code maxLength}</th></tr>
 * <tr><td>{@link JsonPointer#parser()}</td><td>1,024</td><td>8,192</td></tr>
 * <tr><td>{@link JsonPointer#fragmentParser()}</td><td>8,192</td><td>65,536</td></tr>
 * </table>
 *
 * <p>The length is judged first. A text of a length the parser does not take is refused for that, whatever else is
 * wrong with it, with a {@link JsonPointerConstraintException}.
 */
public final class JsonPointerParser {

    private static final int DEFAULT_TEXT_LENGTH = 1_024;
    private static final int DEFAULT_FRAGMENT_LENGTH = 8_192;
    /** How many times its default a limit may be set to. */
    private static final int UPPER_BOUND = 8;

    /** The parsers behind {@link JsonPointer}'s own reads. */
    static final JsonPointerParser TEXT = new Builder(false).build();
    static final JsonPointerParser FRAGMENT = new Builder(true).build();

    /** Judgements beside {@link PointerScanner}'s, below any refusal of its own. */
    private static final long TOO_SHORT = Long.MIN_VALUE;
    private static final long TOO_LONG = Long.MIN_VALUE + 1;

    private final boolean fragment;
    private final int minLength;
    private final int maxLength;

    private JsonPointerParser(Builder options) {
        fragment = options.fragment;
        minLength = options.minLength;
        maxLength = options.maxLength;
    }

    /**
     * The options of a {@link JsonPointerParser}. An option given twice is the second. {@link #build()} judges them
     * together, so they may be given in any order.
     */
    public static final class Builder {

        private final boolean fragment;
        private final int upperBound;
        private int minLength;
        private int maxLength;

        Builder(boolean fragment) {
            this.fragment = fragment;
            maxLength = fragment ? DEFAULT_FRAGMENT_LENGTH : DEFAULT_TEXT_LENGTH;
            upperBound = UPPER_BOUND * maxLength;
        }

        /**
         * The greatest length of a text, in code points: 1,024 unless it is given and 8,192 at most for a pointer's
         * text, and 8,192 and 65,536 for a fragment. At 0 the parser takes the empty text alone.
         */
        public Builder maxLength(int maxLength) {
            this.maxLength = maxLength;
            return this;
        }

        /** The least length of a text, in code points: 0 unless it is given, which is none. */
        public Builder minLength(int minLength) {
            this.minLength = minLength;
            return this;
        }

        /**
         * The parser of these options.
         *
         * @throws IllegalArgumentException if either option is negative, {@code maxLength} is greater than its upper
         *         bound, or {@code minLength} is greater than {@code maxLength}, given or by default
         */
        public JsonPointerParser build() {
            if (minLength < 0) {
                throw new IllegalArgumentException("minLength is negative: " + minLength);
            }
            if (maxLength < 0) {
                throw new IllegalArgumentException("maxLength is negative: " + maxLength);
            }
            if (maxLength > upperBound) {
                throw new IllegalArgumentException("maxLength, " + maxLength + ", is greater than " + upperBound
                        + ", the most it may be");
            }
            if (minLength > maxLength) {
                throw new IllegalArgumentException("minLength, " + minLength + ", is greater than maxLength, "
                        + maxLength);
            }
            return new JsonPointerParser(this);
        }
    }

    /**
     * Reads a pointer from {@code text}, as {@link JsonPointer#parse(CharSequence)} or
     * {@link JsonPointer#parseFragment(CharSequence)} does, under this parser's limits.
     *
     * @throws JsonPointerConstraintException if the text is of a length this parser does not take
     * @throws JsonPointerSyntaxException if the text is not a pointer in the form this parser reads
     * @throws NullPointerException if {@code text} is null
     */
    public JsonPointer parse(CharSequence text) {
        return parse(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * {@link #parse(CharSequence)} of the text {@code text} holds over {@code [from, to)}. A refusal's index is into
     * {@code text}, not into the range.
     *
     * @throws JsonPointerConstraintException if the range is of a length this parser does not take
     * @throws JsonPointerSyntaxException if it is not a pointer in the form this parser reads
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public JsonPointer parse(CharSequence text, int from, int to) {
        long judged = judge(text, from, to);
        return judged < 0 ? refuse(JsonPointerRefusal.throwing(), text, from, to, judged)
                : build(text, from, to, (int) judged);
    }

    /**
     * {@link #parse(CharSequence)} of the octets of {@code text} over {@code [from, to)}, read in place as
     * {@link JsonPointer#parse(byte[], int, int)} or {@link JsonPointer#parseFragment(byte[], int, int)} reads them.
     *
     * @throws JsonPointerConstraintException if the octets are of a number this parser does not take
     * @throws JsonPointerSyntaxException if they are not a pointer in the form this parser reads
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public JsonPointer parse(byte[] text, int from, int to) {
        long judged = judge(text, from, to);
        return judged < 0 ? refuse(JsonPointerRefusal.throwing(), new Octets(text), from, to, judged)
                : build(text, from, to, (int) judged);
    }

    /** The pointer {@code text} holds, or empty where {@link #parse(CharSequence)} would refuse it. */
    public Optional<JsonPointer> tryParse(CharSequence text) {
        return tryParse(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * The pointer {@code text} holds over {@code [from, to)}, or empty where {@link #parse(CharSequence, int, int)}
     * would refuse it.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public Optional<JsonPointer> tryParse(CharSequence text, int from, int to) {
        long judged = judge(text, from, to);
        return judged < 0 ? Optional.empty() : Optional.of(build(text, from, to, (int) judged));
    }

    /**
     * The pointer the octets over {@code [from, to)} hold, or empty where {@link #parse(byte[], int, int)} would
     * refuse them.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public Optional<JsonPointer> tryParse(byte[] text, int from, int to) {
        long judged = judge(text, from, to);
        return judged < 0 ? Optional.empty() : Optional.of(build(text, from, to, (int) judged));
    }

    /** Whether {@link #parse(CharSequence)} would return a pointer. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * Whether {@link #parse(CharSequence, int, int)} would return a pointer.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public boolean isValid(CharSequence text, int from, int to) {
        return judge(text, from, to) >= 0;
    }

    /**
     * Whether {@link #parse(byte[], int, int)} would return a pointer.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public boolean isValid(byte[] text, int from, int to) {
        return judge(text, from, to) >= 0;
    }

    /**
     * What {@code value} makes of the tokens of the pointer {@code text} holds, from {@code start}, and otherwise what
     * {@code refusal} answers, as {@link JsonPointer#parse(CharSequence, Object, JsonPointerValue, JsonPointerRefusal)}
     * says.
     *
     * @param start the value of the empty pointer, which the first token is given
     * @throws NullPointerException if {@code text}, {@code value} or {@code refusal} is null
     */
    public <T> T parse(CharSequence text, T start, JsonPointerValue<T> value, JsonPointerRefusal<T> refusal) {
        return parse(text, 0, Objects.requireNonNull(text, "text").length(), start, value, refusal);
    }

    /**
     * {@link #parse(CharSequence, Object, JsonPointerValue, JsonPointerRefusal)} of the text {@code text} holds over
     * {@code [from, to)}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text}, {@code value} or {@code refusal} is null
     */
    public <T> T parse(CharSequence text, int from, int to, T start, JsonPointerValue<T> value,
            JsonPointerRefusal<T> refusal) {
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(refusal, "refusal");
        long judged = judge(text, from, to);
        if (judged < 0) {
            return refuse(refusal, text, from, to, judged);
        }
        T result = start;
        int at = from;
        while (at < to) {
            int first = at + PointerScanner.separator(text, at, fragment);
            long next = fragment ? PointerScanner.nextFragment(text, first, to)
                    : PointerScanner.nextText(text, first, to);
            at = (int) next;
            if ((next & PointerScanner.DECODE) == 0) {
                result = value.token(result, text, first, at);
            } else {
                String token = fragment ? PointerScanner.decodeFragment(text, first, at)
                        : PointerScanner.decodeText(text, first, at);
                result = value.token(result, token, 0, token.length());
            }
        }
        return result;
    }


    /**
     * {@link #parse(CharSequence, Object, JsonPointerValue, JsonPointerRefusal)} of the octets of {@code text} over
     * {@code [from, to)}, read as {@link #parse(byte[], int, int)} reads them.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text}, {@code value} or {@code refusal} is null
     */
    public <T> T parse(byte[] text, int from, int to, T start, JsonPointerValue<T> value,
            JsonPointerRefusal<T> refusal) {
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(refusal, "refusal");
        long judged = judge(text, from, to);
        if (judged < 0) {
            return refuse(refusal, new Octets(text), from, to, judged);
        }
        T result = start;
        // A token in place is handed as a view of the octets, made once for the call and only where one is.
        Octets view = null;
        int at = from;
        while (at < to) {
            int first = at + PointerScanner.separator(text, at, fragment);
            long next = fragment ? PointerScanner.nextFragment(text, first, to)
                    : PointerScanner.nextText(text, first, to);
            at = (int) next;
            if ((next & PointerScanner.DECODE) == 0) {
                if (view == null) {
                    view = new Octets(text);
                }
                result = value.token(result, view, first, at);
            } else {
                String token = fragment ? PointerScanner.decodeFragment(text, first, at)
                        : PointerScanner.decodeText(text, first, at);
                result = value.token(result, token, 0, token.length());
            }
        }
        return result;
    }

    /**
     * This parser with {@code value} and {@code refusal} bound to it, for a caller that reads many pointers with the
     * same two functions.
     *
     * @throws NullPointerException if an argument is null
     */
    public <T> JsonPointerReader<T> reader(JsonPointerValue<T> value, JsonPointerRefusal<T> refusal) {
        return new JsonPointerReader<>(this, value, refusal);
    }

    /** The scan of a text of a length this parser takes, and otherwise what is wrong with its length. */
    private long judge(CharSequence text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        if (CodePoints.isShorterThan(text, from, to, minLength)) {
            return TOO_SHORT;
        }
        if (CodePoints.isLongerThan(text, from, to, maxLength)) {
            return TOO_LONG;
        }
        return fragment ? PointerScanner.scanFragment(text, from, to) : PointerScanner.scanText(text, from, to);
    }

    private long judge(byte[] text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length);
        if (CodePoints.isShorterThan(text, from, to, minLength)) {
            return TOO_SHORT;
        }
        if (CodePoints.isLongerThan(text, from, to, maxLength)) {
            return TOO_LONG;
        }
        return fragment ? PointerScanner.scanFragment(text, from, to) : PointerScanner.scanText(text, from, to);
    }

    private <T> T refuse(JsonPointerRefusal<T> refusal, CharSequence text, int from, int to, long judged) {
        if (judged == TOO_LONG) {
            return refusal.length(text, from, to, Constraint.MAX_LENGTH, maxLength);
        }
        if (judged == TOO_SHORT) {
            return refusal.length(text, from, to, Constraint.MIN_LENGTH, minLength);
        }
        return refusal.syntax(text, from, to, PointerScanner.reason(judged), PointerScanner.index(judged));
    }

    private JsonPointer build(CharSequence text, int from, int to, int count) {
        return fragment ? buildFragment(text, from, to, count) : buildText(text, from, to, count);
    }

    private JsonPointer build(byte[] text, int from, int to, int count) {
        return fragment ? buildFragment(text, from, to, count) : buildText(text, from, to, count);
    }

    /** A judged text's pointer; a whole {@code String} is held as its text, which a pointer has one of. */
    private static JsonPointer buildText(CharSequence text, int from, int to, int count) {
        if (count == 0) {
            return JsonPointer.EMPTY;
        }
        String[] tokens = new String[count];
        int at = from;
        for (int k = 0; k < count; k++) {
            int start = at + 1;
            long next = PointerScanner.nextText(text, start, to);
            at = (int) next;
            tokens[k] = (next & PointerScanner.DECODE) == 0 ? text.subSequence(start, at).toString()
                    : PointerScanner.decodeText(text, start, at);
        }
        return new JsonPointer(tokens, text instanceof String whole && from == 0 && to == whole.length() ? whole : null);
    }

    private static JsonPointer buildText(byte[] text, int from, int to, int count) {
        if (count == 0) {
            return JsonPointer.EMPTY;
        }
        String[] tokens = new String[count];
        int at = from;
        for (int k = 0; k < count; k++) {
            int start = at + 1;
            long next = PointerScanner.nextText(text, start, to);
            at = (int) next;
            tokens[k] = (next & PointerScanner.DECODE) == 0
                    ? new String(text, start, at - start, StandardCharsets.ISO_8859_1)
                    : PointerScanner.decodeText(text, start, at);
        }
        return new JsonPointer(tokens, null);
    }

    private static JsonPointer buildFragment(Object text, int from, int to, int count) {
        if (count == 0) {
            return JsonPointer.EMPTY;
        }
        String[] tokens = new String[count];
        int at = from;
        for (int k = 0; k < count; k++) {
            int start = at + PointerScanner.separator(text, at, true);
            long next = PointerScanner.nextFragment(text, start, to);
            at = (int) next;
            if ((next & PointerScanner.DECODE) != 0) {
                tokens[k] = PointerScanner.decodeFragment(text, start, at);
            } else if (text instanceof byte[] octets) {
                tokens[k] = new String(octets, start, at - start, StandardCharsets.ISO_8859_1);
            } else {
                tokens[k] = ((CharSequence) text).subSequence(start, at).toString();
            }
        }
        return new JsonPointer(tokens, null);
    }

    /**
     * The quotation of a refused text in a message: of the octets a refusal is handed as {@link Octets}, the text
     * their UTF-8 decodes to, not the view's characters.
     */
    static String quote(CharSequence text, int from, int to) {
        return text instanceof Octets view ? Quote.of(view.octets, from, to) : Quote.of(text, from, to);
    }

    /**
     * Octets read as text, each the character of its value, so that an index into it is an index into the array. A
     * view, made for a caller's function: what it returns from {@code toString} and {@code subSequence} is a copy.
     */
    private static final class Octets implements CharSequence {

        private final byte[] octets;

        Octets(byte[] octets) {
            this.octets = octets;
        }

        @Override
        public int length() {
            return octets.length;
        }

        @Override
        public char charAt(int index) {
            return (char) (octets[index] & 0xFF);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            Objects.checkFromToIndex(start, end, octets.length);
            return new String(octets, start, end - start, StandardCharsets.ISO_8859_1);
        }

        @Override
        public String toString() {
            return new String(octets, StandardCharsets.ISO_8859_1);
        }
    }
}
