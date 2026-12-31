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

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Makes the value of a pointer a read admits, one reference token at a time, from the value the tokens before it
 * made: given to a read of a {@link JsonPointerFormat}, {@link JsonPointerFormat#readValue(CharSequence,
 * JsonPointerValue)}, so that the caller decides what is built, read by read, and one format serves every value. It is
 * a fold. A read begins from a start value, the value of the empty pointer, calls {@link #token} once for each token,
 * in order, and returns what the last call returns, or the start value for the empty pointer. The value can be a node
 * of the caller's document that each token steps into, so that a pointer is evaluated as it is read.
 *
 * <p>A read given a start value begins from it: the document a pointer is evaluated in is given so, to each read. A
 * read given none begins from {@link #start()}, called once for the read, after the text is judged and before the
 * first token: a value function whose fold changes its value makes a new one there, so that no two reads share it.
 *
 * <p>The whole text is judged before {@code start} or {@code token} is first called, so a refused text calls neither.
 * A function that captures nothing serves every read, and where it allocates nothing, neither does the read over a
 * {@link CharSequence} of tokens that need no decoding. {@link #pointer()} is the one that makes a {@link JsonPointer}.
 *
 * <p>It has two methods and neither has a default, so it is no functional interface, and a lambda is not one:
 * {@link #of} makes one of two lambdas, a {@link Supplier} and a {@link TokenFunction}. A class of the caller's own
 * may implement both methods.
 *
 * @param <T> the value the read returns
 */
public interface JsonPointerValue<T> {

    /**
     * The value of the empty pointer, which the first token is given, for a read given no start value: called once
     * for each such read, so that it may return a new value each time. What it returns is the value the first token
     * is given, and the read's result where there is none. A value function may not answer null: every read through
     * it, {@code readValue} and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}.
     */
    T start();

    /**
     * The value after {@code token}'s characters over {@code [from, to)}, given {@code value}, the value of the tokens
     * before it. The characters are the reference token decoded: its {@code ~0} and {@code ~1} read, and in the
     * fragment form its percent-encodings too. Where the token is written as it reads, {@code token} is the caller's
     * own text and the range is where the token is in it; otherwise it is a {@code String} made for the token, the
     * range the whole of it. Over octets, a token written as it reads in ASCII is handed as a view of the caller's
     * array, each character the octet of its value. {@code token} must not be retained past the call. What it
     * returns is the value the next token is given, and a null is passed on. What a fold answers is its last value,
     * and a value function may not answer null: every read through it, {@code readValue} and {@code tryReadValue}
     * alike, throws a {@link NullPointerException} whose message is {@code the value function answered null}.
     */
    T token(T value, CharSequence token, int from, int to);

    /**
     * The value function whose start is {@code start}'s value and whose fold is {@code token}.
     *
     * @throws NullPointerException if a function is null
     */
    static <T> JsonPointerValue<T> of(Supplier<? extends T> start, TokenFunction<T> token) {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(token, "token");
        return new JsonPointerValue<>() {

            @Override
            public T start() {
                return start.get();
            }

            @Override
            public T token(T value, CharSequence text, int from, int to) {
                return token.token(value, text, from, to);
            }
        };
    }

    /**
     * The value function whose read answers what {@link JsonPointerFormat#readJsonPointer(CharSequence)} answers: the
     * pointer of its start value's tokens and then the text's, so that a read given no start value reads the text's
     * pointer. {@code readJsonPointer} calls no value function. Its
     * {@code token} steps from a null value as from the empty pointer, and a read of the empty pointer answers its
     * start value, as with every value function, and so throws from a null start. A format reading with it calls
     * {@code start} as for any value function and never {@code token}: it builds the pointer directly, its array of
     * tokens sized once, and answers what a fold through the two methods answers.
     */
    static JsonPointerValue<JsonPointer> pointer() {
        return PointerValue.INSTANCE;
    }

    /** {@link JsonPointerValue#token}, as a function of its own for {@link #of}. */
    @FunctionalInterface
    interface TokenFunction<T> {

        /** As {@link JsonPointerValue#token}. */
        T token(T value, CharSequence token, int from, int to);
    }
}
