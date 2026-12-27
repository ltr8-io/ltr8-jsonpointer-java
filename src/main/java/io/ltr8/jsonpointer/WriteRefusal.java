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

/**
 * What a write of a {@link JsonPointerFormat} throws in place of the text of a value it refuses: the format is built
 * with one, and throws what it answers. A write refuses where the format's read would refuse the text it would write.
 * Each method is handed the format that refused, whose options it may read back, and why; it answers the exception to
 * throw, which must not be null. It is called only where a write refuses, and the destination is then as it was.
 * Nothing handed is to be retained past the call. No method has a default.
 *
 * <p>Three methods. A write of a {@code String} is handed the caller's own text, the very sequence, in {@code syntax}
 * and in the {@code length} of a text, since it costs nothing. A write of a pointer or of a caller's tokens is refused
 * for its length alone, in the {@code length} of no text: a pointer's text can be long, and is not spelled to be
 * handed, so a caller who would name the value in a message keeps it where it called the write.
 */
public interface WriteRefusal {

    /**
     * The exception for {@code text}, a {@code String} to be written as it is, which the format's read refuses for
     * {@code reason} at {@code index}, an index into {@code text}. It is the caller's own text, the very sequence.
     */
    RuntimeException syntax(CharSequence text, JsonPointerFormat format, Reason reason, int index);

    /**
     * The exception for {@code text}, a {@code String} to be written as it is, whose length in code points
     * {@code constraint} refuses. It is the caller's own text, the very sequence.
     *
     * @param count the length of {@code text} in code points, counted only for the refusal
     * @param bound the bound in force that {@code constraint} names, the format's {@code maxLength()} or
     *        {@code minLength()}
     */
    RuntimeException length(CharSequence text, JsonPointerFormat format, Constraint constraint, long count,
            long bound);

    /**
     * The exception for a write whose text's length in code points, in the format's form, {@code constraint} refuses:
     * of a pointer, into a {@code StringBuilder} or a {@code byte[]}, or of a caller's tokens. It is handed nothing of
     * the value, whose text is not made for it.
     *
     * @param count the length of the text the write would write, in code points, counted only for the refusal
     * @param bound the bound in force that {@code constraint} names, the format's {@code maxLength()} or
     *        {@code minLength()}
     */
    RuntimeException length(JsonPointerFormat format, Constraint constraint, long count, long bound);

    /**
     * The refusal a format writes with where it is given none: a {@link JsonPointerSyntaxException} or a
     * {@link JsonPointerConstraintException}, as a read of the text would throw, holding nothing of what it is handed.
     */
    static WriteRefusal throwing() {
        return Refusals.WRITE;
    }
}
