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
 * {@link ReadRefusal#throwing()} and {@link WriteRefusal#throwing()}: a caller wanting the library's exceptions is
 * given these, so that the exceptions' constructors stay out of the public surface.
 */
final class Refusals {

    static final ReadRefusal READ = new ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, JsonPointerFormat format, Reason reason,
                int index) {
            return new JsonPointerSyntaxException(reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, JsonPointerFormat format,
                Constraint constraint) {
            return Refusals.length(format, constraint);
        }
    };

    static final WriteRefusal WRITE = new WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, JsonPointerFormat format, Reason reason, int index) {
            return new JsonPointerSyntaxException(reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, JsonPointerFormat format, Constraint constraint) {
            return Refusals.length(format, constraint);
        }

        @Override
        public RuntimeException length(JsonPointer pointer, JsonPointerFormat format, Constraint constraint) {
            return Refusals.length(format, constraint);
        }

        @Override
        public RuntimeException length(List<? extends CharSequence> tokens, JsonPointerFormat format,
                Constraint constraint) {
            return Refusals.length(format, constraint);
        }
    };

    /** The library's refusal of a length, holding the bound in force that {@code constraint} names. */
    private static JsonPointerConstraintException length(JsonPointerFormat format, Constraint constraint) {
        return new JsonPointerConstraintException(constraint,
                constraint == Constraint.MAX_LENGTH ? format.maxLength() : format.minLength());
    }

    private Refusals() {
    }
}
