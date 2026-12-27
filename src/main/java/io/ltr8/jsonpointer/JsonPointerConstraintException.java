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

/**
 * Thrown by a read of a text whose length is not one its {@link JsonPointerFormat} takes, and by a write of a text
 * that would be such, with the default refusals, and by nothing else: the text is longer than the format's
 * {@code maxLength}, which every format has, or shorter than its {@code minLength}. {@link #constraint()}
 * says which, and is the same in every port of this library, {@link #bound()} gives that option's figure and
 * {@link #count()} the text's length in code points; the message is for reading, and may change. Like a syntax
 * exception, it holds nothing of the text: its message states the constraint and the bound, and the count is a figure
 * of the text, no part of it.
 *
 * <p>The length is judged before anything else of the text, so a text refused for it may be no JSON Pointer. A text
 * that is none, of a length the format takes, is refused with a {@link JsonPointerSyntaxException}.
 */
public final class JsonPointerConstraintException extends JsonPointerParserException {

    /**
     * The option that refused a text for its length, which is counted in code points: every member is a length, and
     * reaches a caller's refusal through {@link JsonPointerFormat.ReadRefusal#length} and
     * {@link JsonPointerFormat.WriteRefusal#length} alone, there being no other constraint. A minor version may add a
     * constraint; a caller that matches every constraint keeps a default arm. A new kind of refusal, a new subtype of
     * {@link JsonPointerParserException}, is a change a caller sees: it breaks a switch over the kinds with no default.
     */
    public enum Constraint {

        /** The text is shorter than the format's {@code minLength}. */
        MIN_LENGTH,

        /** The text is longer than the format's {@code maxLength}. */
        MAX_LENGTH
    }

    private final Constraint constraint;
    private final long bound;
    private final long count;

    JsonPointerConstraintException(Constraint constraint, long bound, long count) {
        super(switch (constraint) {
            case MIN_LENGTH -> "the text is shorter than minLength, ";
            case MAX_LENGTH -> "the text is longer than maxLength, ";
        } + bound + " code points");
        this.constraint = constraint;
        this.bound = bound;
        this.count = count;
    }

    /** The option that refused the text. */
    public Constraint constraint() {
        return constraint;
    }

    /**
     * The format's {@code minLength} or {@code maxLength}, the one {@link #constraint()} names, in code points: the
     * option's figure, and nothing of the text.
     */
    public long bound() {
        return bound;
    }

    /**
     * The length in code points of the text {@link #constraint()} held to {@link #bound()}: of the text read, or of the
     * text a write would have written, in the format's form. Every constraint is a length, so every refusal has one.
     */
    public long count() {
        return count;
    }
}
