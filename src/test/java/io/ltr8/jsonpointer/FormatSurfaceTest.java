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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.jsonpointer.JsonPointerFormat.Form;
import io.ltr8.jsonpointer.JsonPointerFormat.ReadRefusal;
import io.ltr8.jsonpointer.JsonPointerFormat.WriteRefusal;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/** The format's surface: what it reads and writes, its options, and its two refusals, and nothing else. */
class FormatSurfaceTest {

    @Test
    void theFormatReadsEachTypeAndTheTextAsGivenAndWritesThem() {
        Set<String> members = new TreeSet<>();
        for (String read : List.of("readJsonPointer", "tryReadJsonPointer", "readString", "tryReadString",
                "isValid")) {
            members.add(read + "(CharSequence)");
            members.add(read + "(CharSequence,int,int)");
            members.add(read + "(byte[],int,int)");
        }
        for (String read : List.of("readValue", "tryReadValue")) {
            members.addAll(List.of(read + "(CharSequence,JsonPointerValue)",
                    read + "(CharSequence,int,int,JsonPointerValue)", read + "(byte[],int,int,JsonPointerValue)",
                    read + "(CharSequence,Object,JsonPointerValue)",
                    read + "(CharSequence,int,int,Object,JsonPointerValue)",
                    read + "(byte[],int,int,Object,JsonPointerValue)"));
        }
        members.addAll(List.of("write(StringBuilder,JsonPointer)", "write(StringBuilder,List)",
                "write(StringBuilder,String)", "write(byte[],int,JsonPointer)", "isWritable(CharSequence)",
                "isWritable(JsonPointer)", "isWritable(List)", "builder()", "form()", "minLength()", "maxLength()",
                "maxLengthCeiling()", "field STANDARD", "field FRAGMENT"));
        assertEquals(members, publicMembers(JsonPointerFormat.class));
        assertEquals(Set.of("form(Form)", "minLength(long)", "maxLength(long)", "readRefusal(ReadRefusal)",
                "writeRefusal(WriteRefusal)", "build()"), publicMembers(JsonPointerFormat.Builder.class));
        assertEquals(List.of(Form.TEXT, Form.FRAGMENT), List.of(Form.values()));
        // A figure is a long, and its accessor answers the figure in force, the default included.
        for (String length : List.of("minLength", "maxLength", "maxLengthCeiling")) {
            assertEquals(long.class, method(JsonPointerFormat.class, length).getReturnType());
        }
    }

    private static Method method(Class<?> type, String name, Class<?>... parameters) {
        try {
            return type.getMethod(name, parameters);
        } catch (NoSuchMethodException e) {
            throw new AssertionError(e);
        }
    }

    /**
     * One read and one write of each host type in the plain shapes a tie binds by signature, {@code (CharSequence)T},
     * {@code (CharSequence,int,int)T} and {@code (StringBuilder,T)void}: exactly one of each, whatever its name.
     */
    @Test
    void eachHostTypeHasOneReadOfEachPlainShapeAndOneWrite() {
        for (Class<?> type : List.of(JsonPointer.class, String.class)) {
            assertEquals(1, shapes(type, CharSequence.class), type::toString);
            assertEquals(1, shapes(type, CharSequence.class, int.class, int.class), type::toString);
            assertEquals(1, shapes(void.class, StringBuilder.class, type), type::toString);
        }
    }

    private static long shapes(Class<?> result, Class<?>... parameters) {
        return Arrays.stream(JsonPointerFormat.class.getMethods())
                .filter(m -> !Modifier.isStatic(m.getModifiers()) && m.getReturnType() == result
                        && Arrays.equals(m.getParameterTypes(), parameters))
                .count();
    }

    /** No method of either refusal has a default, so that one answers every kind itself; neither is a lambda. */
    @Test
    void theRefusalsAnswerAnExceptionForEachKindAndHaveNoDefault() {
        // Each handed what was read, then the format that refused, then why; a length its count and its bound as a
        // long, though the format answers the bound too, as every refusal of a length carries its figure.
        assertEquals(Set.of("syntax(CharSequence,int,int,JsonPointerFormat,Reason,int)",
                "length(CharSequence,int,int,JsonPointerFormat,Constraint,long,long)", "throwing()"),
                publicMembers(ReadRefusal.class));
        // Three: the syntax of a String, handed the caller's text; the length of every write, handed no text; and a
        // value the form cannot spell, handed nothing of it.
        assertEquals(Set.of("syntax(CharSequence,JsonPointerFormat,Reason,int)",
                "length(JsonPointerFormat,Constraint,long,long)", "unwritable(JsonPointerFormat,Reason)", "throwing()"),
                publicMembers(WriteRefusal.class));
        for (Class<?> refusal : List.of(ReadRefusal.class, WriteRefusal.class)) {
            assertFalse(refusal.isAnnotationPresent(FunctionalInterface.class));
            for (Method method : refusal.getDeclaredMethods()) {
                assertFalse(method.isDefault(), method::toString);
                if (!Modifier.isStatic(method.getModifiers())) {
                    assertEquals(RuntimeException.class, method.getReturnType(), method::toString);
                }
            }
        }
    }

    /** Every field final and no constructor public: a format is made by its builder alone, and does not change. */
    @Test
    void aFormatIsImmutableAndMadeByItsBuilderAlone() {
        for (Field field : JsonPointerFormat.class.getDeclaredFields()) {
            assertTrue(Modifier.isFinal(field.getModifiers()), field::toString);
        }
        for (Class<?> type : List.of(JsonPointerFormat.class, JsonPointerFormat.Builder.class)) {
            assertTrue(Modifier.isFinal(type.getModifiers()), type::toString);
            for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                assertFalse(Modifier.isPublic(constructor.getModifiers()), constructor::toString);
            }
        }
    }

    /** No public method returns null where it answers nothing: each such is an {@code Optional}. */
    @Test
    void noReadAnswersNullForNothing() {
        for (Method method : JsonPointerFormat.class.getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers()) && method.getName().startsWith("try")) {
                assertEquals(java.util.Optional.class, method.getReturnType(), method::toString);
            }
        }
    }

    static Set<String> publicMembers(Class<?> type) {
        Set<String> members = new TreeSet<>();
        for (Method method : type.getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers()) && !method.isSynthetic() && !method.isBridge()) {
                StringJoiner parameters = new StringJoiner(",", method.getName() + "(", ")");
                for (Class<?> parameter : method.getParameterTypes()) {
                    parameters.add(parameter.getSimpleName());
                }
                members.add(parameters.toString());
            }
        }
        for (Constructor<?> constructor : type.getDeclaredConstructors()) {
            if (Modifier.isPublic(constructor.getModifiers())) {
                members.add("new " + constructor);
            }
        }
        for (Field field : type.getDeclaredFields()) {
            if (Modifier.isPublic(field.getModifiers())) {
                members.add("field " + field.getName());
            }
        }
        return members;
    }
}
