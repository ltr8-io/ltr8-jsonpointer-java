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
import io.ltr8.unicode.units.CodePoints;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Reads a JSON Pointer from its text and writes it back, in one form and under one set of options: from
 * {@link #builder()}. Immutable, and as safe to share between threads as the refusals it is built with; safe where it
 * is given none.
 *
 * <p>The form is the pointer's own text, §3, or its URI fragment identifier, §6 ({@link Form}): one value, a sequence
 * of reference tokens, written in two ways. A text is held to a length in code points, judged before anything else of
 * it, as it is written: a {@code ~0} is two and a {@code %C3%A9} six, a character beyond U+FFFF one and a surrogate
 * that is not half of a pair one. Of octets it is the code points they decode to, each maximal subpart of an
 * ill-formed sequence one. A range is held to its own length.
 *
 * <table>
 * <caption>The bounds of each form, in code points</caption>
 * <tr><th></th><th>{@code maxLength} by default</th><th>The greatest {@code maxLength}</th></tr>
 * <tr><td>{@link Form#TEXT}</td><td>1,024</td><td>8,192</td></tr>
 * <tr><td>{@link Form#FRAGMENT}</td><td>8,192</td><td>65,536</td></tr>
 * </table>
 *
 * <p>A read takes a whole text, a range {@code [from, to)} of one, or a range of the octets of a {@code byte[]}: UTF-8
 * for the text, ASCII for the fragment. Each read is named for what it answers: {@link #readJsonPointer}, the pointer;
 * {@link #readString}, the text as it was given; and {@link #readValue(CharSequence, JsonPointerValue)}, what the
 * caller's value function folds of the tokens, given at the read, from its start or from one the read is given. The
 * whole text is judged before the value function is first called. A refused read throws what the format's
 * {@link ReadRefusal} answers. {@code tryRead} and its siblings answer empty in place of refusing, and
 * {@link #isValid} a boolean; neither calls the refusal, and neither makes an exception. An index counts the caller's
 * unit from the start of the caller's buffer: UTF-16 units of a {@code CharSequence}, octets of a {@code byte[]}.
 *
 * <p>A write appends the text that a read of this format gives back as the same pointer: in the text form the one
 * text a pointer has, and in the fragment form the spelling with the fewest percent-encodings, in upper case. It
 * refuses where that read would refuse the text, which for a pointer is only for its length, through the format's
 * {@link WriteRefusal}, handed the format, the constraint, the count and the bound and no value or text, and the
 * destination is then as it was. A write of a caller's tokens refuses too where a token holds what no form spells, a
 * surrogate that is not half of a pair, through the refusal's {@code unwritable}, handed the reason alone. A write of a
 * {@code String} appends it as given, where a read of it would succeed; a refusal for its syntax is handed the caller's
 * own text, and one for its length no text.
 *
 * <p>So a pointer this format reads is one it writes, for every option but a bound on the text's length. The bound
 * judges the text, and a write chooses one spelling, which may be shorter than {@code minLength} though the text read
 * was not: in the fragment form {@code /%61} is read under a {@code minLength} of 4, and its pointer is written
 * {@code /a}, which this format refuses. The fewest encodings are the fewest code points, so a {@code maxLength} never
 * parts them, and the text form has one text of a pointer. {@link #readString} with
 * {@link #write(StringBuilder, String)} goes both ways always, keeping the spelling read.
 *
 * <p>Text and octets must not change during a call, and nothing retains them after the call returns, save that a
 * pointer read from a whole {@code String} in the text form holds it as its {@link JsonPointer#text()}. Every method
 * refuses a null argument with a {@link NullPointerException} naming it, save the start value of a fold, which is the
 * caller's.
 */
public final class JsonPointerFormat {

    /** The format of the text form and no option set: RFC 6901's reading, and the library's refusals. */
    public static final JsonPointerFormat STANDARD = builder().build();

    /** The format of the fragment form and no other option set. */
    public static final JsonPointerFormat FRAGMENT = builder().form(Form.FRAGMENT).build();

    private static final int DEFAULT_TEXT_LENGTH = 1_024;
    private static final int DEFAULT_FRAGMENT_LENGTH = 8_192;
    /** How many times its default a bound may be set to. */
    private static final int UPPER_BOUND = 8;

    /** Judgements beside {@link PointerScanner}'s, below any refusal of its own. */
    private static final long TOO_SHORT = Long.MIN_VALUE;
    private static final long TOO_LONG = Long.MIN_VALUE + 1;

    /**
     * The two forms a pointer is written in. A choice between readings of one value, so the form is an option of a
     * format and not a format of its own.
     */
    public enum Form {

        /**
         * The pointer's text, §3: empty, or a {@code /} before each token, a {@code ~} in a token written {@code ~0}
         * and a {@code /} written {@code ~1}, and every other code point standing for itself.
         */
        TEXT,

        /**
         * The pointer's URI fragment identifier, §6: RFC 3986's {@code fragment}, without the {@code #} before it,
         * percent-decoded to octets that must be UTF-8, which are the pointer's text. Percent-encoding is read in
         * either case, and any octet may be percent-encoded: {@code %2F} is a {@code /} and separates tokens, and
         * {@code %7E0}, {@code ~%30} and {@code %7E%30} are each the escape {@code ~0}. The {@code #} is refused as
         * any other character the production does not admit.
         */
        FRAGMENT
    }

    private final Form form;
    private final boolean fragment;
    /** The bounds in force: the given, or the form's default. */
    private final int minLength;
    private final int maxLength;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;

    private JsonPointerFormat(Builder builder, int minLength, int maxLength) {
        form = builder.form;
        fragment = builder.form == Form.FRAGMENT;
        this.minLength = minLength;
        this.maxLength = maxLength;
        readRefusal = builder.readRefusal;
        writeRefusal = builder.writeRefusal;
    }

    /** A builder of the text form, no bound but its default, and the library's refusals. */
    public static Builder builder() {
        return new Builder();
    }

    /** The form this format reads and writes. */
    public Form form() {
        return form;
    }

    /** The least length of a text in force, in code points: what the builder was given, else 0. */
    public long minLength() {
        return minLength;
    }

    /**
     * The greatest length of a text in force, in code points: what the builder was given, else the form's default,
     * 1,024 in the text form and 8,192 in the fragment form.
     */
    public long maxLength() {
        return maxLength;
    }

    /**
     * The greatest {@code maxLength} the builder takes for this format's form, in code points: 8,192 in the text form
     * and 65,536 in the fragment form, eight times the form's default. It is a bound on the option, and no limit: a
     * text past it is refused for {@code MAX_LENGTH} like any other. A {@code MAX_LENGTH} refusal whose
     * {@code bound()} is the format's {@code maxLengthCeiling()} cannot be moved by raising the option.
     */
    public long maxLengthCeiling() {
        return ceiling(form);
    }

    /** The form's default {@code maxLength}, in code points. */
    private static int defaultLength(Form form) {
        return form == Form.FRAGMENT ? DEFAULT_FRAGMENT_LENGTH : DEFAULT_TEXT_LENGTH;
    }

    /** The greatest {@code maxLength} of the form, which {@link Builder#build()} and {@link #maxLengthCeiling()} share. */
    private static int ceiling(Form form) {
        return UPPER_BOUND * defaultLength(form);
    }

    // ---- The pointer ----

    /** As {@link #readJsonPointer(CharSequence, int, int)}, of the whole of {@code text}. */
    public JsonPointer readJsonPointer(CharSequence text) {
        return readJsonPointer(text, 0, length(text));
    }

    /**
     * The pointer {@code [from, to)} of {@code text} holds, if the options admit it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link JsonPointerSyntaxException} where the text is no pointer in the format's form, or a
     *         {@link JsonPointerConstraintException} where its length is not one the format takes
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public JsonPointer readJsonPointer(CharSequence text, int from, int to) {
        long judged = judge(text, from, to);
        if (judged < 0) {
            throw refusal(text, from, to, judged);
        }
        return build(text, from, to, (int) judged, JsonPointer.EMPTY);
    }

    /**
     * As {@link #readJsonPointer(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}, read in
     * place: UTF-8 in the text form, where octets that are not well-formed UTF-8 are refused as {@code ENCODING}, and
     * ASCII in the fragment form, where an octet beyond ASCII is refused as {@code CHARACTER}. The refusal is handed
     * them as a {@link CharSequence} whose every character is the octet of its value, and its index counts octets.
     */
    public JsonPointer readJsonPointer(byte[] text, int from, int to) {
        long judged = judge(text, from, to);
        if (judged < 0) {
            throw refusal(text, from, to, judged);
        }
        return build(text, from, to, (int) judged, JsonPointer.EMPTY);
    }

    /** As {@link #tryReadJsonPointer(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<JsonPointer> tryReadJsonPointer(CharSequence text) {
        return tryReadJsonPointer(text, 0, length(text));
    }

    /**
     * The pointer {@link #readJsonPointer(CharSequence, int, int)} would answer, or empty where it would refuse the
     * text. The refusal is not called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<JsonPointer> tryReadJsonPointer(CharSequence text, int from, int to) {
        long judged = judge(text, from, to);
        return judged < 0 ? Optional.empty() : Optional.of(build(text, from, to, (int) judged, JsonPointer.EMPTY));
    }

    /** As {@link #tryReadJsonPointer(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<JsonPointer> tryReadJsonPointer(byte[] text, int from, int to) {
        long judged = judge(text, from, to);
        return judged < 0 ? Optional.empty() : Optional.of(build(text, from, to, (int) judged, JsonPointer.EMPTY));
    }

    // ---- A fold of the caller's ----

    /** As {@link #readValue(CharSequence, int, int, JsonPointerValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, JsonPointerValue<T> value) {
        return readValue(text, 0, length(text), value);
    }

    /**
     * What {@code value} folds of the tokens of the pointer {@code [from, to)} of {@code text} holds, from its
     * {@link JsonPointerValue#start()}, called once for the read, if the options admit the text. The whole text is
     * judged before either function is first called, so a refused text calls neither; what either throws is the
     * read's. A value function may not answer null: every read through it, {@code readValue} and
     * {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is {@code the value function
     * answered null}, so an empty {@code tryReadValue} always means a refusal. What a fold answers is its last value;
     * a null between tokens is passed on.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or the value function's last value is null,
     *         with the message {@code "the value function answered null"}
     */
    public <T> T readValue(CharSequence text, int from, int to, JsonPointerValue<T> value) {
        checked(text, from, to);
        Objects.requireNonNull(value, "value");
        long judged = judge(text, from, to);
        if (judged < 0) {
            throw refusal(text, from, to, judged);
        }
        return answered(fold(text, from, to, (int) judged, value, value.start()));
    }

    /** As {@link #readValue(CharSequence, int, int, JsonPointerValue)}, of the octets {@code [from, to)} of {@code text}. */
    public <T> T readValue(byte[] text, int from, int to, JsonPointerValue<T> value) {
        checked(text, from, to);
        Objects.requireNonNull(value, "value");
        long judged = judge(text, from, to);
        if (judged < 0) {
            throw refusal(text, from, to, judged);
        }
        return answered(fold(text, from, to, (int) judged, value, value.start()));
    }

    /** As {@link #readValue(CharSequence, int, int, Object, JsonPointerValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, T start, JsonPointerValue<T> value) {
        return readValue(text, 0, length(text), start, value);
    }

    /**
     * {@link #readValue(CharSequence, int, int, JsonPointerValue)} with the fold begun from {@code start}, not from the
     * value function's start, which is not called: the document a pointer is evaluated in, or a value of the caller's
     * own for this read. With {@link JsonPointerValue#pointer()}, the pointer of {@code start}'s tokens and then the
     * text's.
     *
     * @param start the value of the empty pointer, which the first token is given and the read answers where there is
     *        none, whatever the value function; a null start is the caller's to give, and a read of the empty text
     *        from it throws, as any fold whose last value is null does
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or the fold's last value is null, with the
     *         message {@code "the value function answered null"}
     */
    public <T> T readValue(CharSequence text, int from, int to, T start, JsonPointerValue<T> value) {
        checked(text, from, to);
        Objects.requireNonNull(value, "value");
        long judged = judge(text, from, to);
        if (judged < 0) {
            throw refusal(text, from, to, judged);
        }
        return answered(fold(text, from, to, (int) judged, value, start));
    }

    /**
     * As {@link #readValue(CharSequence, int, int, Object, JsonPointerValue)}, of the octets {@code [from, to)} of
     * {@code text}.
     */
    public <T> T readValue(byte[] text, int from, int to, T start, JsonPointerValue<T> value) {
        checked(text, from, to);
        Objects.requireNonNull(value, "value");
        long judged = judge(text, from, to);
        if (judged < 0) {
            throw refusal(text, from, to, judged);
        }
        return answered(fold(text, from, to, (int) judged, value, start));
    }

    /** As {@link #tryReadValue(CharSequence, int, int, JsonPointerValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadValue(CharSequence text, JsonPointerValue<T> value) {
        return tryReadValue(text, 0, length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, JsonPointerValue)} would answer, or empty where it would refuse
     * the text. The refusal is not called. A value function may not answer null: every read through it,
     * {@code readValue} and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}, so an empty {@code tryReadValue} always means a refusal.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or the value function's last value is null,
     *         with the message {@code "the value function answered null"}
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, JsonPointerValue<T> value) {
        checked(text, from, to);
        Objects.requireNonNull(value, "value");
        long judged = judge(text, from, to);
        return judged < 0 ? Optional.empty()
                : Optional.of(answered(fold(text, from, to, (int) judged, value, value.start())));
    }

    /** As {@link #tryReadValue(CharSequence, int, int, JsonPointerValue)}, of the octets {@code [from, to)}. */
    public <T> Optional<T> tryReadValue(byte[] text, int from, int to, JsonPointerValue<T> value) {
        checked(text, from, to);
        Objects.requireNonNull(value, "value");
        long judged = judge(text, from, to);
        return judged < 0 ? Optional.empty()
                : Optional.of(answered(fold(text, from, to, (int) judged, value, value.start())));
    }

    /** As {@link #tryReadValue(CharSequence, int, int, Object, JsonPointerValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadValue(CharSequence text, T start, JsonPointerValue<T> value) {
        return tryReadValue(text, 0, length(text), start, value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, Object, JsonPointerValue)} would answer, or empty where it would
     * refuse the text. The refusal is not called. A value function may not answer null: every read through it,
     * {@code readValue} and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}, so an empty {@code tryReadValue} always means a refusal.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or the fold's last value is null, with the
     *         message {@code "the value function answered null"}
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, T start, JsonPointerValue<T> value) {
        checked(text, from, to);
        Objects.requireNonNull(value, "value");
        long judged = judge(text, from, to);
        return judged < 0 ? Optional.empty() : Optional.of(answered(fold(text, from, to, (int) judged, value, start)));
    }

    /**
     * As {@link #tryReadValue(CharSequence, int, int, Object, JsonPointerValue)}, of the octets {@code [from, to)} of
     * {@code text}.
     */
    public <T> Optional<T> tryReadValue(byte[] text, int from, int to, T start, JsonPointerValue<T> value) {
        checked(text, from, to);
        Objects.requireNonNull(value, "value");
        long judged = judge(text, from, to);
        return judged < 0 ? Optional.empty() : Optional.of(answered(fold(text, from, to, (int) judged, value, start)));
    }

    // ---- The text as given ----

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as it was given, if {@link #readJsonPointer(CharSequence, int, int)}
     * would read it: judged by every option, and refused as that read refuses it. A whole {@code String} is answered
     * itself.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public String readString(CharSequence text, int from, int to) {
        long judged = judge(text, from, to);
        if (judged < 0) {
            throw refusal(text, from, to, judged);
        }
        return string(text, from, to);
    }

    /**
     * As {@link #readString(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}: the text they
     * are, decoded from UTF-8 in the text form and from ASCII in the fragment form.
     */
    public String readString(byte[] text, int from, int to) {
        long judged = judge(text, from, to);
        if (judged < 0) {
            throw refusal(text, from, to, judged);
        }
        return string(text, from, to);
    }

    /** As {@link #tryReadString(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<String> tryReadString(CharSequence text) {
        return tryReadString(text, 0, length(text));
    }

    /**
     * What {@link #readString(CharSequence, int, int)} would answer, or empty where it would refuse the text. The
     * refusal is not called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<String> tryReadString(CharSequence text, int from, int to) {
        return judge(text, from, to) < 0 ? Optional.empty() : Optional.of(string(text, from, to));
    }

    /** As {@link #tryReadString(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public Optional<String> tryReadString(byte[] text, int from, int to) {
        return judge(text, from, to) < 0 ? Optional.empty() : Optional.of(string(text, from, to));
    }

    // ---- The check ----

    /** As {@link #isValid(CharSequence, int, int)}, of the whole of {@code text}. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, length(text));
    }

    /**
     * Whether a read of {@code [from, to)} of {@code text} would succeed: no function is called, and no exception made.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public boolean isValid(CharSequence text, int from, int to) {
        return judge(text, from, to) >= 0;
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the octets {@code [from, to)} of {@code text}. */
    public boolean isValid(byte[] text, int from, int to) {
        return judge(text, from, to) >= 0;
    }

    // ---- The writes ----

    /**
     * Appends the text of {@code pointer} in the format's form to {@code sink}, which a read of this format reads back
     * to an equal pointer: in the text form its one text, and in the fragment form its text in UTF-8 with each octet
     * RFC 3986's {@code fragment} does not admit percent-encoded in upper case, as RFC 3986 §2.1 recommends.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link JsonPointerConstraintException}, where the text would be of a length the format does not take
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, JsonPointer pointer) {
        Objects.requireNonNull(sink, "sink");
        judgeWritten(Objects.requireNonNull(pointer, "pointer"));
        String held = pointer.heldText();
        if (fragment) {
            PointerText.appendFragment(sink, pointer.tokens);
        } else if (held != null) {
            sink.append(held);
        } else {
            PointerText.appendText(sink, pointer.tokens);
        }
    }

    /**
     * Appends the text of the pointer of {@code tokens}, in order, as {@link #write(StringBuilder, JsonPointer)}
     * appends a pointer's: the tokens a {@link JsonPointerValue} is handed, decoded, so that a caller's own type is
     * written as it is read. The tokens are read once to be judged, before anything is appended, and then to be
     * appended. Every token is read in full to be judged, whatever the bound, since a surrogate that is not half of a
     * pair is looked for in each before the length is: the cost of the judging is the tokens' length, not the bound's,
     * and the one pass that looks also counts the length a refusal is handed.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers: its {@code unwritable}, by default a
     *         {@link JsonPointerTextException} of {@code LONE_SURROGATE}, where a token holds a surrogate that is not
     *         half of a pair, which no read hands a value function and no form spells, judged before the length; and
     *         its {@code length} as {@link #write(StringBuilder, JsonPointer)} refuses
     * @throws NullPointerException if an argument or a token is null
     */
    public void write(StringBuilder sink, List<? extends CharSequence> tokens) {
        Objects.requireNonNull(sink, "sink");
        CharSequence[] parts = parts(tokens);
        long length = PointerText.spelledLength(parts, fragment);
        if (length == PointerText.UNSPELLED) {
            throw writeRefusal.unwritable(this, JsonPointerTextException.Reason.LONE_SURROGATE);
        }
        Constraint broken = length > maxLength ? Constraint.MAX_LENGTH : length < minLength ? Constraint.MIN_LENGTH : null;
        if (broken != null) {
            throw writeRefusal.length(this, broken, length, bound(broken));
        }
        if (fragment) {
            PointerText.appendFragment(sink, parts);
        } else {
            PointerText.appendText(sink, parts);
        }
    }

    /**
     * Appends {@code text} to {@code sink} as it is given, where {@link #readString(CharSequence)} reads it.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers where the read would refuse the text:
     *         its {@code syntax}, handed the text, the reason and the index, or its {@code length}, handed the
     *         constraint, the count and the bound and no text
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, String text) {
        Objects.requireNonNull(sink, "sink");
        long judged = judge(Objects.requireNonNull(text, "text"), 0, text.length());
        if (judged < 0) {
            throw judged == TOO_LONG ? writeRefusal.length(this, Constraint.MAX_LENGTH, CodePoints.length(text), maxLength)
                    : judged == TOO_SHORT
                    ? writeRefusal.length(this, Constraint.MIN_LENGTH, CodePoints.length(text), minLength)
                    : writeRefusal.syntax(text, this, PointerScanner.reason(judged), PointerScanner.index(judged));
        }
        sink.append(text);
    }

    /**
     * Writes the text of {@code pointer} in the format's form into {@code destination} from {@code offset}, as
     * {@link #write(StringBuilder, JsonPointer)} writes it: in UTF-8 in the text form, and as ASCII octets in the
     * fragment form. {@link JsonPointer#textOctets()} and {@link JsonPointer#fragmentOctets()} count them.
     *
     * @return the index after the last octet written
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, as {@link #write(StringBuilder,
     *         JsonPointer)} refuses, before anything is written
     * @throws IndexOutOfBoundsException if {@code destination} holds fewer octets from {@code offset} than the text is
     *         written in, before anything is written
     * @throws NullPointerException if an argument is null
     */
    public int write(byte[] destination, int offset, JsonPointer pointer) {
        Objects.requireNonNull(destination, "destination");
        judgeWritten(Objects.requireNonNull(pointer, "pointer"));
        return fragment ? PointerText.writeFragment(pointer.tokens, destination, offset)
                : PointerText.writeText(pointer.tokens, destination, offset);
    }

    /**
     * Whether {@link #write(StringBuilder, String)} of {@code text} would write it, and not refuse it: what
     * {@link #isValid(CharSequence)} answers, the write of a text being refused exactly where its read is. Nothing is
     * allocated, and neither refusal is called.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public boolean isWritable(CharSequence text) {
        return isValid(Objects.requireNonNull(text, "text"));
    }

    /**
     * Whether {@link #write(StringBuilder, JsonPointer)} of {@code pointer} would write it, and not refuse it. No text
     * is made, nothing is allocated, and neither refusal is called. A caller who wants the constraint, the count and the
     * bound writes, and the format's {@link WriteRefusal} is handed them with the format.
     *
     * @throws NullPointerException if {@code pointer} is null
     */
    public boolean isWritable(JsonPointer pointer) {
        return broken(Objects.requireNonNull(pointer, "pointer").tokens) == null;
    }

    /**
     * Whether {@link #write(StringBuilder, List)} of {@code tokens} would write them, and not refuse them: false too
     * where a token holds a surrogate that is not half of a pair, which that write refuses as unwritable. The list is
     * copied to an array once, as the write copies it, and nothing else is allocated; no refusal is called. Every token
     * is read in full, once, whatever the bound, since the surrogate is looked for in each: the cost is the tokens'
     * length, not the bound's.
     *
     * @throws NullPointerException if {@code tokens} or a token is null
     */
    public boolean isWritable(List<? extends CharSequence> tokens) {
        long length = PointerText.spelledLength(parts(tokens), fragment);
        return length != PointerText.UNSPELLED && length >= minLength && length <= maxLength;
    }

    /** Refuses {@code pointer} through the write refusal, handed its text's length, where that length is refused. */
    private void judgeWritten(JsonPointer pointer) {
        Constraint broken = broken(pointer.tokens);
        if (broken != null) {
            throw writeRefusal.length(this, broken, PointerText.length(pointer.tokens, fragment, Long.MAX_VALUE - 1),
                    bound(broken));
        }
    }

    private int bound(Constraint broken) {
        return broken == Constraint.MAX_LENGTH ? maxLength : minLength;
    }

    private Constraint broken(CharSequence[] tokens) {
        long length = PointerText.length(tokens, fragment, maxLength);
        return length > maxLength ? Constraint.MAX_LENGTH : length < minLength ? Constraint.MIN_LENGTH : null;
    }

    /** The caller's tokens, copied once so that what is judged is what is written, each refused where it is null. */
    private static CharSequence[] parts(List<? extends CharSequence> tokens) {
        CharSequence[] parts = Objects.requireNonNull(tokens, "tokens").toArray(new CharSequence[0]);
        for (CharSequence part : parts) {
            Objects.requireNonNull(part, "token");
        }
        return parts;
    }

    // ---- The read ----

    private static int length(CharSequence text) {
        return Objects.requireNonNull(text, "text").length();
    }

    private static void checked(CharSequence text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
    }

    private static void checked(byte[] text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length);
    }

    /** The range as a {@code String}: a whole {@code String} is itself, and nothing is copied twice. */
    private static String string(CharSequence text, int from, int to) {
        if (text instanceof String string) {
            return string.substring(from, to);
        }
        return new StringBuilder(to - from).append(text, from, to).toString();
    }

    private String string(byte[] text, int from, int to) {
        return new String(text, from, to - from, fragment ? StandardCharsets.ISO_8859_1 : StandardCharsets.UTF_8);
    }

    /** The scan of a text of a length this format takes, and otherwise what is wrong with its length. */
    private long judge(CharSequence text, int from, int to) {
        checked(text, from, to);
        if (CodePoints.isShorterThan(text, from, to, minLength)) {
            return TOO_SHORT;
        }
        if (CodePoints.isLongerThan(text, from, to, maxLength)) {
            return TOO_LONG;
        }
        return fragment ? PointerScanner.scanFragment(text, from, to) : PointerScanner.scanText(text, from, to);
    }

    private long judge(byte[] text, int from, int to) {
        checked(text, from, to);
        if (CodePoints.isShorterThan(text, from, to, minLength)) {
            return TOO_SHORT;
        }
        if (CodePoints.isLongerThan(text, from, to, maxLength)) {
            return TOO_LONG;
        }
        return fragment ? PointerScanner.scanFragment(text, from, to) : PointerScanner.scanText(text, from, to);
    }

    /** The read refusal's exception for {@code [from, to)} of {@code text}, which is handed the very sequence. */
    private RuntimeException refusal(CharSequence text, int from, int to, long judged) {
        if (judged == TOO_LONG || judged == TOO_SHORT) {
            return length(text, from, to, judged, CodePoints.length(text, from, to));
        }
        return readRefusal.syntax(text, from, to, this, PointerScanner.reason(judged), PointerScanner.index(judged));
    }

    /** The read refusal's exception for octets, handed a view of them made for the call, and their code points. */
    private RuntimeException refusal(byte[] text, int from, int to, long judged) {
        Octets octets = new Octets(text);
        if (judged == TOO_LONG || judged == TOO_SHORT) {
            return length(octets, from, to, judged, CodePoints.length(text, from, to));
        }
        return readRefusal.syntax(octets, from, to, this, PointerScanner.reason(judged), PointerScanner.index(judged));
    }

    private RuntimeException length(CharSequence text, int from, int to, long judged, long count) {
        return judged == TOO_LONG ? readRefusal.length(text, from, to, this, Constraint.MAX_LENGTH, count, maxLength)
                : readRefusal.length(text, from, to, this, Constraint.MIN_LENGTH, count, minLength);
    }

    /**
     * What a value function answered, which is never null: a null would be taken for a refusal by a caller of a
     * {@code tryRead}, and is none.
     */
    private static <T> T answered(T value) {
        if (value == null) {
            throw new NullPointerException("the value function answered null");
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    private <T> T fold(CharSequence text, int from, int to, int count, JsonPointerValue<T> value, T start) {
        if (value == JsonPointerValue.pointer()) {
            return (T) build(text, from, to, count, (JsonPointer) start);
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

    @SuppressWarnings("unchecked")
    private <T> T fold(byte[] text, int from, int to, int count, JsonPointerValue<T> value, T start) {
        if (value == JsonPointerValue.pointer()) {
            return (T) build(text, from, to, count, (JsonPointer) start);
        }
        T result = start;
        // A token in place is handed as a view of the octets, made once for the read and only where one is.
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

    private JsonPointer build(CharSequence text, int from, int to, int count, JsonPointer start) {
        if (count == 0) {
            return start;
        }
        JsonPointer base = start == null ? JsonPointer.EMPTY : start;
        return fragment ? buildFragment(text, from, to, count, base) : buildText(text, from, to, count, base);
    }

    private JsonPointer build(byte[] text, int from, int to, int count, JsonPointer start) {
        if (count == 0) {
            return start;
        }
        JsonPointer base = start == null ? JsonPointer.EMPTY : start;
        return fragment ? buildFragment(text, from, to, count, base) : buildText(text, from, to, count, base);
    }

    private static String[] extend(JsonPointer base, int count) {
        String[] tokens = new String[base.tokens.length + count];
        System.arraycopy(base.tokens, 0, tokens, 0, base.tokens.length);
        return tokens;
    }

    /** A judged text's pointer; a whole {@code String} is held as its text, which a pointer has one of. */
    private static JsonPointer buildText(CharSequence text, int from, int to, int count, JsonPointer base) {
        String[] tokens = extend(base, count);
        int at = from;
        for (int k = base.tokens.length; k < tokens.length; k++) {
            int start = at + 1;
            long next = PointerScanner.nextText(text, start, to);
            at = (int) next;
            tokens[k] = (next & PointerScanner.DECODE) == 0 ? text.subSequence(start, at).toString()
                    : PointerScanner.decodeText(text, start, at);
        }
        return new JsonPointer(tokens, base.tokens.length == 0 && text instanceof String whole && from == 0
                && to == whole.length() ? whole : null);
    }

    private static JsonPointer buildText(byte[] text, int from, int to, int count, JsonPointer base) {
        String[] tokens = extend(base, count);
        int at = from;
        for (int k = base.tokens.length; k < tokens.length; k++) {
            int start = at + 1;
            long next = PointerScanner.nextText(text, start, to);
            at = (int) next;
            tokens[k] = (next & PointerScanner.DECODE) == 0
                    ? new String(text, start, at - start, StandardCharsets.ISO_8859_1)
                    : PointerScanner.decodeText(text, start, at);
        }
        return new JsonPointer(tokens, null);
    }

    private static JsonPointer buildFragment(Object text, int from, int to, int count, JsonPointer base) {
        String[] tokens = extend(base, count);
        int at = from;
        for (int k = base.tokens.length; k < tokens.length; k++) {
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
     * The options of a {@link JsonPointerFormat} and its refusals, each the form's default or the library's until
     * given; an option given twice is the second. {@link #build()} judges them together, so they may be given in any
     * order.
     */
    public static final class Builder {

        private Form form = Form.TEXT;
        private OptionalLong minLength = OptionalLong.empty();
        private OptionalLong maxLength = OptionalLong.empty();
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /** The form read and written: {@link Form#TEXT} unless it is given. */
        public Builder form(Form form) {
            this.form = Objects.requireNonNull(form, "form");
            return this;
        }

        /**
         * The greatest length of a text, in code points: 1,024 unless it is given and 8,192 at most in the text form,
         * and 8,192 and 65,536 in the fragment form, the most a format answers as {@link #maxLengthCeiling()}. At 0
         * the format takes the empty text alone.
         */
        public Builder maxLength(long maxLength) {
            this.maxLength = OptionalLong.of(maxLength);
            return this;
        }

        /** The least length of a text, in code points: none unless it is given. */
        public Builder minLength(long minLength) {
            this.minLength = OptionalLong.of(minLength);
            return this;
        }

        /** What a read throws in place of a value it refuses: {@link ReadRefusal#throwing()} until given. */
        public Builder readRefusal(ReadRefusal refusal) {
            readRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /** What a write throws in place of a text it refuses: {@link WriteRefusal#throwing()} until given. */
        public Builder writeRefusal(WriteRefusal refusal) {
            writeRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /**
         * The format of these options and refusals.
         *
         * @throws IllegalArgumentException if either length is negative, {@code maxLength} is greater than its upper
         *         bound, or {@code minLength} is greater than {@code maxLength}, given or by default
         */
        public JsonPointerFormat build() {
            int upperBound = ceiling(form);
            long max = maxLength.orElse(defaultLength(form));
            long min = minLength.orElse(0);
            if (min < 0) {
                throw new IllegalArgumentException("minLength is negative: " + min);
            }
            if (max < 0) {
                throw new IllegalArgumentException("maxLength is negative: " + max);
            }
            if (max > upperBound) {
                throw new IllegalArgumentException("maxLength, " + max + ", is greater than " + upperBound
                        + ", the most it may be");
            }
            if (min > max) {
                throw new IllegalArgumentException("minLength, " + min + ", is greater than maxLength, " + max);
            }
            return new JsonPointerFormat(this, (int) min, (int) max);
        }
    }

    /**
     * What a read of a {@link JsonPointerFormat} throws in place of a value for a text it refuses: the format is built
     * with one, and throws what it answers, so that the caller owns the refusal's type and its wording. Each method is
     * given the sequence and the range the read was given, the format that refused, whose options it may read back, and
     * why it refused, and answers the exception to throw, which must not be null. It is called only where a read refuses,
     * and never by a {@code tryRead} or {@code isValid}.
     *
     * <p>Over octets it is handed them as a {@link CharSequence} whose every character is the octet of its value, made for
     * the call. The sequence must not be retained past the call. No method has a default, so that a refusal answers each
     * kind itself: every format has a bound on a text's length, so one that answered only {@code syntax} would fail at a
     * long text.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which is not a JSON Pointer in the format's form.
         *
         * @param reason what was wrong, as {@link JsonPointerSyntaxException#reason()} says it
         * @param index where, as {@link JsonPointerSyntaxException#index()} says it: into {@code text}, not into the range
         */
        RuntimeException syntax(CharSequence text, int from, int to, JsonPointerFormat format, Reason reason, int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, whose length {@code constraint} refuses. It is judged before
         * anything else of the text, which may be no pointer.
         *
         * @param count the length of {@code [from, to)} in code points, of octets the code points they decode to, counted
         *        only for the refusal: a read that is not refused, a {@code tryRead} and {@code isValid} count no further
         *        than the bound, and a read that throws counts the whole range after judging it, so that the part
         *        the judging read is read twice
         * @param bound the bound in force that {@code constraint} names, in code points: the format's
         *        {@code maxLength()} or {@code minLength()}
         */
        RuntimeException length(CharSequence text, int from, int to, JsonPointerFormat format, Constraint constraint,
                long count, long bound);

        /**
         * The refusal a format reads with where it is given none: a {@link JsonPointerSyntaxException} or a
         * {@link JsonPointerConstraintException}, holding the reason and the index, or the constraint and the bound, and
         * nothing of the text.
         */
        static ReadRefusal throwing() {
            return Refusals.READ;
        }
    }

    /**
     * What a write of a {@link JsonPointerFormat} throws in place of the text of a value it refuses: the format is
     * built with one, and throws what it answers. A write refuses where the format's read would refuse the text it
     * would write, or where the form has no text for the value. Each method is handed the format that refused, whose
     * options it may read back, and why; it answers the exception to throw, which must not be null. It is called only
     * where a write refuses, and the destination is then as it was. Nothing handed is to be retained past the call. No
     * method has a default.
     *
     * <p>Three methods. {@code syntax} is reached by a write of a {@code String} alone, the one write whose text can
     * be no pointer, and is handed the caller's own text. {@code length} is reached by every write and is handed no
     * text, only the count and the bound. {@code unwritable} is reached by a write of a caller's tokens alone, where
     * one holds what no form spells, and is handed nothing of the value.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, a {@code String} to be written as it is, which the format's read refuses
         * for {@code reason} at {@code index}, an index into {@code text}. It is the caller's own text, the very
         * sequence.
         */
        RuntimeException syntax(CharSequence text, JsonPointerFormat format, Reason reason, int index);

        /**
         * The exception for a write whose text's length in code points, in the format's form, {@code constraint}
         * refuses: of a pointer, into a {@code StringBuilder} or a {@code byte[]}, of a caller's tokens, or of a
         * {@code String}. It is handed no text: a pointer's is not made for it.
         *
         * @param count the length of the text the write would write, in code points, counted only for the refusal:
         *        of a pointer, after the judging, so that the part it read is read twice; of a caller's tokens, in
         *        the one pass that judges them
         * @param bound the bound in force that {@code constraint} names, the format's {@code maxLength()} or
         *        {@code minLength()}
         */
        RuntimeException length(JsonPointerFormat format, Constraint constraint, long count, long bound);

        /**
         * The exception for a write by tokens of a value the form has no text for, as {@code reason} says: a token
         * that holds a surrogate that is not half of a pair. It is handed nothing of the value, and is judged before
         * the length, which such a value does not have.
         */
        RuntimeException unwritable(JsonPointerFormat format, JsonPointerTextException.Reason reason);

        /**
         * The refusal a format writes with where it is given none: a {@link JsonPointerSyntaxException}, a
         * {@link JsonPointerConstraintException} or a {@link JsonPointerTextException}, holding nothing of what it is
         * handed.
         */
        static WriteRefusal throwing() {
            return Refusals.WRITE;
        }
    }
}
