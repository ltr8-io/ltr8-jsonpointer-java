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
import java.util.List;

/**
 * What a write of a {@link JsonPointerFormat} throws in place of the text of a value it refuses: the format is built
 * with one, and throws what it answers. A write refuses where the format's read would refuse the text it would write.
 * Each method is handed what the write was asked to write, as it was given and with nothing made from it, so that a
 * caller who binds a write once can word a message that names the value; then the format that refused, whose options
 * it may read back, and why. It answers the exception to throw, which must not be null. It is called only where a
 * write refuses, and the destination is then as it was. Nothing handed is to be retained past the call. No method has
 * a default.
 *
 * <p>Four methods: a {@code String} is refused for its syntax or its length, and a pointer and a caller's tokens, which
 * are always a pointer, for their length alone.
 */
public interface WriteRefusal {

    /**
     * The exception for {@code text}, a {@code String} to be written as it is, which the format's read refuses for
     * {@code reason} at {@code index}, an index into {@code text}.
     */
    RuntimeException syntax(CharSequence text, JsonPointerFormat format, Reason reason, int index);

    /**
     * The exception for {@code text}, a {@code String} to be written as it is, whose length in code points
     * {@code constraint} refuses: {@code bound} is the bound in force that it names, the format's {@code maxLength()}
     * or {@code minLength()}.
     */
    RuntimeException length(CharSequence text, JsonPointerFormat format, Constraint constraint, long bound);

    /**
     * The exception for {@code pointer}, to be written into a {@code StringBuilder} or a {@code byte[]}, whose text's
     * length in code points in the format's form {@code constraint} refuses. The text is not made to be handed.
     */
    RuntimeException length(JsonPointer pointer, JsonPointerFormat format, Constraint constraint, long bound);

    /**
     * The exception for the pointer of {@code tokens}, the list a write by tokens was given, whose text's length in
     * code points in the format's form {@code constraint} refuses.
     */
    RuntimeException length(List<? extends CharSequence> tokens, JsonPointerFormat format, Constraint constraint,
            long bound);

    /**
     * The refusal a format writes with where it is given none: a {@link JsonPointerSyntaxException} or a
     * {@link JsonPointerConstraintException}, as a read of the text would throw, holding nothing of what it is handed.
     */
    static WriteRefusal throwing() {
        return Refusals.WRITE;
    }
}
