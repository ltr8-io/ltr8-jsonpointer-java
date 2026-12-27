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
     *        than the bound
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
