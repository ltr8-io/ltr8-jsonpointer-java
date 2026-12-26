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
 * Each method answers the exception to throw, which must not be null; it is called only where a write refuses, and
 * the destination is then as it was. No method has a default.
 */
public interface WriteRefusal {

    /**
     * The exception for {@code text}, a {@code String} to be written as it is, which the format's read refuses for
     * {@code reason} at {@code index}, an index into {@code text}. The text must not be retained past the call.
     */
    RuntimeException syntax(CharSequence text, Reason reason, int index);

    /**
     * The exception for a text to be written, made from a value or given as a {@code String}, whose length in code
     * points {@code constraint} refuses: {@code bound} is the format's {@code minLength} or {@code maxLength}.
     */
    RuntimeException length(Constraint constraint, int bound);

    /**
     * The refusal a format writes with where it is given none: a {@link JsonPointerSyntaxException} or a
     * {@link JsonPointerConstraintException}, as a read of the text would throw, holding nothing of the text.
     */
    static WriteRefusal throwing() {
        return Refusals.WRITE;
    }
}
