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
import java.util.Objects;

/**
 * Answers a parse's refusal, given as arguments and not as an exception: what a parse calls in place of throwing, so
 * that the caller decides what a refusal is, and bound to a parser by {@link JsonPointerParser.Builder#reading}. It
 * returns the parse's result or throws: the caller's own exception, or a value the caller reads as refused. What it
 * returns is not judged again.
 *
 * <p>It answers a text that is no pointer at {@link #syntax}, and a text of a length the parser does not take at
 * {@link #length}. Both are the caller's to answer, and neither throws unless the caller's does: every parser has a
 * limit on a text's length, so a refusal that answered only {@code syntax} would be thrown at for a long text.
 * {@link #of} makes a refusal of two lambdas, one a kind.
 *
 * <p>It receives the sequence and the range the parse was given, so that a function capturing nothing serves every
 * call, and a refusal it handles allocates nothing over a {@link CharSequence}. Over octets it is handed them as a
 * {@link CharSequence} whose every character is the octet of its value, made for the call. The sequence must not be
 * retained past the call. {@link #throwing()} is the refusal {@code parse} uses.
 *
 * @param <T> the value the parse returns
 */
public interface JsonPointerRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not a JSON Pointer in the form read.
     *
     * @param reason what was wrong, as {@link JsonPointerSyntaxException#reason()} says it
     * @param index where, as {@link JsonPointerSyntaxException#index()} says it: into {@code text}, not into the range
     * @return the parse's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);

    /**
     * Answers text over {@code [from, to)} of {@code text} whose length {@code constraint} refuses. It is judged before
     * anything else of the text, which may be no pointer.
     *
     * @param bound the parser's {@code minLength} or {@code maxLength}, the one {@code constraint} names, in code points
     * @return the parse's result
     */
    T length(CharSequence text, int from, int to, Constraint constraint, int bound);

    /**
     * The refusal that answers each kind by its own function: {@code syntax} a text that is no pointer, and
     * {@code length} a text of a length the parser does not take.
     *
     * @throws NullPointerException if a function is null
     */
    static <T> JsonPointerRefusal<T> of(SyntaxFunction<T> syntax, LengthFunction<T> length) {
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(length, "length");
        return new JsonPointerRefusal<>() {

            @Override
            public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return syntax.syntax(text, from, to, reason, index);
            }

            @Override
            public T length(CharSequence text, int from, int to, Constraint constraint, int bound) {
                return length.length(text, from, to, constraint, bound);
            }
        };
    }

    /**
     * The refusal {@link JsonPointer#parse(CharSequence)} uses: it throws a {@link JsonPointerSyntaxException} or a
     * {@link JsonPointerConstraintException} with the reason, index, constraint and message {@code parse} gives, and
     * returns nothing, so it serves a parse of any value.
     */
    @SuppressWarnings("unchecked")
    static <T> JsonPointerRefusal<T> throwing() {
        return (JsonPointerRefusal<T>) ThrowingRefusal.INSTANCE;
    }

    /** {@link JsonPointerRefusal#syntax}, as a function of its own for {@link #of}. */
    @FunctionalInterface
    interface SyntaxFunction<T> {

        /** As {@link JsonPointerRefusal#syntax}. */
        T syntax(CharSequence text, int from, int to, Reason reason, int index);
    }

    /** {@link JsonPointerRefusal#length}, as a function of its own for {@link #of}. */
    @FunctionalInterface
    interface LengthFunction<T> {

        /** As {@link JsonPointerRefusal#length}. */
        T length(CharSequence text, int from, int to, Constraint constraint, int bound);
    }
}
