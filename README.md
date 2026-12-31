# ltr8-jsonpointer

ltr8-jsonpointer reads and writes JSON Pointers, [RFC 6901](https://www.rfc-editor.org/rfc/rfc6901): a sequence of
reference tokens, written as text in which each token follows a `/`. The value is `JsonPointer`, immutable and equal
by its tokens, with §4's rule for a token that indexes an array. `JsonPointerFormat` reads a pointer from its text and
writes it back, in either of the RFC's textual forms, under one set of options. A pointer here is text and tokens: the
library holds no document and evaluates nothing.

It is the Java port of the ltr8-jsonpointer project, one library in several languages, whose hub is
[ltr8-io/ltr8-jsonpointer](https://github.com/ltr8-io/ltr8-jsonpointer). The documentation of the ltr8 libraries is published
at https://ltr8.io.

## Requirements

- Java 21 or later: the jar is compiled with `--release 21`.
- One dependency, [ltr8-unicode-units](https://github.com/ltr8-io/ltr8-unicode-units) 1.0.0
  (`io.ltr8:ltr8-unicode-units`, module `io.ltr8.unicode.units`), which counts a text's code points and judges them,
  and none outside the ltr8 libraries.

The JPMS module is `io.ltr8.jsonpointer`, exporting the package `io.ltr8.jsonpointer`.
The coordinates are `io.ltr8:ltr8-jsonpointer:1.0.0`, on Maven Central:

```kotlin
implementation("io.ltr8:ltr8-jsonpointer:1.0.0")
```

```xml
<dependency>
    <groupId>io.ltr8</groupId>
    <artifactId>ltr8-jsonpointer</artifactId>
    <version>1.0.0</version>
</dependency>
```

## What it covers, and what it does not

- **§3, the pointer's text**, exactly: `json-pointer = *( "/" reference-token )`, a `~` in a token written `~0` and a
  `/` written `~1`. The empty pointer, and tokens that are empty strings, are pointers like any other.
- **§6, the URI fragment identifier**: the text in UTF-8 with every octet RFC 3986's `fragment` does not admit
  percent-encoded.
- **§4's array index**, as functions over a decoded token: whether it is an index (`0`, or digits not led by `0`),
  its value, and whether it is `-`, the element after the last.

Not here:

- **§4's evaluation** against a document, and **§7's error handling**, which the RFC leaves to each application. A
  caller evaluating a pointer takes its tokens, or reads them one at a time as they are read (below), and judges a
  token against an array with `arrayIndex` and `isAfterLast`.
- **§5's JSON string representation**: a pointer in a JSON string is that string's own escaping, which the JSON
  parser reads. Parse the string's value, not its JSON spelling.
- **Relative JSON Pointer**, an Internet-Draft and not a published standard, and **JSON Patch**, RFC 6902.

## What it reads, and what it refuses

A pointer is a sequence of Unicode code points (§3, "specified in characters"). Text that is not one is refused,
never passed through: a lone surrogate in a `CharSequence`, and octets that are not well-formed UTF-8 (an overlong
form, an encoded surrogate, a code point past U+10FFFF, a sequence cut short).

**The text** is any `CharSequence`, or its UTF-8 in a `byte[]`. Every code point stands for itself but `/`, which
begins a token, and `~`, which must be followed by `0` or `1`. Escapes are read from left to right, so `~01` is the
token `~1`, never `/`, as §4 requires. A pointer has exactly one text, so the text written is the text read.

**The fragment** is RFC 3986's `fragment` production, **without the `#`** that separates it from the rest of a URI:
what a URI parser hands back as the fragment, `java.net.URI.getRawFragment()` among them. A `#` is refused like any
other character the production does not admit, so `#/foo` is refused at index 0; a caller holding the whole URI
reads the range after its `#`. The fragment is a URI's, not an IRI's: a character beyond ASCII is refused, and must
be percent-encoded. Percent-encoding is read in either case, any octet may be percent-encoded, and the decoded
octets are the pointer's text: `%2F` is a `/` and separates tokens, and `%7E0`, `~%30` and `%7E%30` are each the
escape `~0`. A fragment is
written with the fewest percent-encodings, in upper case, as RFC 3986 §2.1 recommends, so it may differ from the
spelling read; `JsonPointerFormat.FRAGMENT.readJsonPointer("/%61").fragment()` is `/a`.

A text is held to [a length](#the-bound-on-a-texts-length) before anything else is judged of it. It is then
judged in layers, and the refusal is the first in text order of the lowest layer that refuses: the
fragment's grammar, read only in the fragment form; then the encoding; then the pointer. A refusal is a
`JsonPointerSyntaxException` with a reason and an index into the caller's sequence, which counts `char`s, UTF-16
units, over a `CharSequence`, and octets over a `byte[]`:

| Reason | What is wrong | Index |
|---|---|---|
| `CHARACTER` | in the fragment, a character its grammar does not admit: anything but a letter, a digit, one of ``-._~!$&'()*+,;=:@/?`` and a `%` that begins an encoding; the `#`, a space, and anything beyond ASCII among them | that character |
| `PERCENT` | in the fragment, a `%` not followed by two hexadecimal digits | the `%` |
| `ENCODING` | not a sequence of code points: a lone surrogate; octets, or a fragment's decoded octets, that are not well-formed UTF-8 | the surrogate, or the first octet of the ill-formed sequence (in the fragment, the character it is written in, a `%` if encoded) |
| `START` | a non-empty pointer whose first character is not `/` | its first character |
| `ESCAPE` | a `~` not followed by `0` or `1`, the end included | the `~` (in the fragment, the `%` of a `%7E`) |

A minor version may add a reason; a caller that matches every reason keeps a default arm. A new kind of refusal,
a new subtype of `JsonPointerParserException`, is a change a caller sees: it breaks a switch over the kinds with no
`default`.

A refusal holds nothing of the text, and is safe to log: no character or octet of it and nothing made from it, in its
message, its accessors or a cause, of which it has none. Its message states the reason and the index, as
`expected '0' or '1' after '~' at index 4`, or the bound. A caller who wants to show the text quotes it itself, with
ltr8-unicode-units' `Quote.of`. Refusals are not meant to be serialized; no serialized form is kept between versions.

**An array index** is `0` or digits not led by `0`, of any length, as §4's `array-index` says (`isArrayIndex`). Its
value (`arrayIndex`) is from 0 to 2<sup>53</sup> - 1, the greatest integer every port of this library holds exactly,
JavaScript's included; past it, and for a token that is not an index, the value is -1. `isAfterLast` is the token
`-`.

## The bound on a text's length

Every read holds its text to a maximum length, and so does every write:

| What is read | Default `maxLength` | At most | What is counted |
|---|---|---|---|
| a pointer's text, by `JsonPointerFormat.STANDARD` and a format of `Form.TEXT` | 1,024 | 8,192 | code points of the text, a refusal's `count()` |
| a fragment, by `JsonPointerFormat.FRAGMENT` and a format of `Form.FRAGMENT` | 8,192 | 65,536 | code points of the text, a refusal's `count()` |

The bounds are this library's: RFC 6901 bounds no pointer, and RFC 3986 no fragment. The length is of the text as it is
written, or of the range where one is read: `~0` is two code points, and in a fragment `%C3%A9` is six. A character
beyond U+FFFF counts one, and so does a lone surrogate. Over octets the length is the code points they decode to,
each maximal subpart of an ill-formed sequence one: `E2 82`, a character cut short, is one.

A text past its bound is refused for that, whatever else is wrong with it. A code point is at most two `char`s and four
octets, so a bound of n code points reads at most 2n `char`s or 4n octets: a text of more is refused with none read,
and one of n or fewer is within the bound with none read, so the cost of the judging does not grow with the text. A
refusal is then handed the count, the text's code points, which is counted only for it: a `tryRead` and `isValid`
count nothing more. A read that throws reads the text twice: up to just past the bound to judge it, and then the whole
range from its start to count it, so the part the judging read is read again. A write of a pointer refused for its
length does the same over the text it would write. A write of a caller's tokens reads them once, in full whatever the
bound, since a lone surrogate is looked for in each before the length, and that pass counts as it looks. The
refusal is a `JsonPointerConstraintException` and no `JsonPointerSyntaxException`; both are a
`JsonPointerParserException`, an `IllegalArgumentException`. It has no index. Its `constraint()` is `MAX_LENGTH`, or
`MIN_LENGTH` where a caller has set a `minLength`, its `bound()` is that option's figure, in code points, its
`count()` is the text's length in code points, of the text read or of the text a write would have written in the
format's form, and its message states the bound, as `the text is longer than maxLength, 1024 code points`. Every
constraint is a length, so every such refusal has its count: `/😀😀😀` under a `maxLength` of 3 is refused with
`bound()` 3 and `count()` 4, and a token of one `😀` written as a fragment, `/%F0%9F%98%80`, under a `maxLength` of
12 with `bound()` 12 and `count()` 13.
A minor version may add a constraint; a caller that matches every constraint keeps a default arm, and a new kind of
refusal breaks a switch over the kinds with no `default`.

**To tell a text too long from one that is no pointer** where `tryReadJsonPointer` is empty or `isValid` false, read
the text and catch `JsonPointerParserException`, sealed over the two, or build the format with a `ReadRefusal`
([below](#the-callers-functions)): it is called at `length` for the one and at `syntax` for the other. A switch over
the two needs no `default`:

```java
try {
    JsonPointerFormat.STANDARD.readJsonPointer(text);
} catch (JsonPointerParserException e) {
    switch (e) {
        case JsonPointerSyntaxException syntax -> System.err.println(syntax.reason() + " at " + syntax.index());
        case JsonPointerConstraintException length ->
                System.err.println(length.constraint() + " " + length.bound() + ", the text of " + length.count());
    }
}
```

**To raise it**, a caller makes a format, up to the greatest bound of the table, which a format answers as
`maxLengthCeiling()`, by its form: 8,192 or 65,536. A `MAX_LENGTH` refusal whose `bound()` is the format's
`maxLengthCeiling()` cannot be moved by raising the option.

```java
JsonPointerFormat longer = JsonPointerFormat.builder().maxLength(4_096).build();
JsonPointer deep = longer.readJsonPointer("/definitions".repeat(100));  // 1,200 code points, which STANDARD refuses
JsonPointerFormat fragments = JsonPointerFormat.builder().form(Form.FRAGMENT).maxLength(20_000).build();
```

A format's options are `form`, `maxLength` and `minLength`, whose figures are a `long`, and `form()`, `maxLength()`
and `minLength()` read back what holds in the format: `maxLength()` answers the bound in force, what was given or else
the form's default, 1,024 or 8,192, and `minLength()` what was given or else 0, each a `long`. `form()` answers `TEXT`
where no form was given, the standard's reading. A `maxLength` of 0 takes the empty pointer alone. Options no text
could meet, or past the greatest bound, are refused by `build()` with an `IllegalArgumentException`, and so is a
figure past an `int`, which is never cut to one.

There is no way to say no bound. A pointer longer than 8,192 code points takes a parser of the caller's own, whose tokens
`JsonPointer.of` makes a pointer of: **making a pointer from its tokens is not bounded, nor are its `text()` and
`fragment()`**, nor the functions over a token, `arrayIndex` among them. A format's write is bounded as its read is
([below](#the-format)).

## Use

```java
JsonPointerFormat text = JsonPointerFormat.STANDARD;
JsonPointer pointer = text.readJsonPointer("/a~1b/m~0n/0");             // JsonPointerSyntaxException if not
pointer.tokens();                                                        // [a/b, m~n, 0]
pointer.size(); pointer.token(2);                                        // 3, "0"
JsonPointerFormat.FRAGMENT.readJsonPointer("/c%25d");                    // the token c%d; no '#'
JsonPointerFormat.FRAGMENT.readJsonPointer(uri, uri.indexOf('#') + 1, uri.length());   // a range of the whole URI
Optional<JsonPointer> maybe = text.tryReadJsonPointer(input);
boolean isOne = text.isValid(buffer, from, to);                          // a range of a larger CharSequence
JsonPointer fromOctets = text.readJsonPointer(utf8, from, to);           // a range of a byte[], read in place
String asGiven = JsonPointerFormat.FRAGMENT.readString("/%61");          // "/%61": judged, and kept as given

JsonPointer.of("a/b", "", "~").text();                                   // "/a~1b//~0"
JsonPointer.of("a b", "é").fragment();                              // "/a%20b/%C3%A9"
pointer.parent(); pointer.child("next");                                 // without the last token; with one more

JsonPointer.arrayIndex("12");                                            // 12; -1 for "01", "-", "x"
JsonPointer.isAfterLast("-");                                            // true

int end = text.write(out, at, pointer);                                  // its UTF-8 at `at`
end = JsonPointerFormat.FRAGMENT.write(out, end, pointer);               // its ASCII at `end`
text.write(builder, pointer);                                            // appended, no String made
text.write(builder, List.of("x", "y"));                                  // a caller's tokens: "/x/y"
```

`JsonPointer.of` refuses a token holding a lone surrogate with an `IllegalArgumentException`, so every pointer is a
sequence of code points and its text is well-formed UTF-8. `parent()` of the empty pointer throws
`IllegalStateException`. Each write into a `byte[]` returns the index after what it wrote, and refuses an array too
short from the offset with an `IndexOutOfBoundsException` before writing anything; `textOctets()` and
`fragmentOctets()` say how many it writes, and throw `ArithmeticException` where that is more than an `int` holds, as
`fragment()` does. A pointer read from a whole `String` holds it as its text, and any other makes its text once,
when first asked.

## The format

`JsonPointerFormat` reads a pointer and writes it back, under one set of options: one object for both ways, made by
`JsonPointerFormat.builder()…build()`, immutable, safe to share between threads where its refusals are, and not
generic in what it reads.

- **The form** is an option, `form(Form.TEXT)`, the default, or `form(Form.FRAGMENT)`: one value written two ways.
  `JsonPointerFormat.STANDARD` is the text form of no option set, and `JsonPointerFormat.FRAGMENT` the fragment form.
  The other options are `minLength` and `maxLength`, whose default and greatest figures are the form's,
  [above](#the-bound-on-a-texts-length).
- **The reads** are each of a `CharSequence`, a range `[from, to)` of one, and a range of a `byte[]`:
  `readJsonPointer`; `readString`, the text as it was given, judged by every option, as a `String`; and
  `readValue(text, value)` and `readValue(text, start, value)`, a `JsonPointerValue` given at the read
  ([below](#the-callers-functions)). `tryRead…` beside each answers empty in place of refusing, and `isValid` a
  boolean; neither calls the refusal or makes an exception. A `readString` of octets decodes them as UTF-8 in the
  text form, and as ASCII in the fragment form, which admits nothing else.
- **The refusals** are on the builder: `readRefusal(ReadRefusal)` and `writeRefusal(WriteRefusal)`, the interfaces
  `JsonPointerFormat.ReadRefusal` and `JsonPointerFormat.WriteRefusal`. Each method answers the exception to throw, and
  never a value; `ReadRefusal.throwing()` and `WriteRefusal.throwing()`, the default, answer
  `JsonPointerSyntaxException` and `JsonPointerConstraintException`, and a write's `unwritable` a
  `JsonPointerTextException`. Each method is handed the format that refused, whose options it may read back, then why:
  the reason and an `int` index, the constraint, the count and the bound, or the reason a value is unwritable. The count
  is the text's length in code points, counted only for the refusal, and the bound is the one in force, which the
  format's `maxLength()` or `minLength()` also answers; both are a `long`.
  - A read's are `syntax(text, from, to, format, reason, index)` and `length(text, from, to, format, constraint,
    count, bound)`. Each is handed the very sequence the read was given, the same reference, with the range, so that
    a caller may know its call by it. A read of octets hands a view of the caller's array made for the call, each
    character the octet of its value, of the array's whole length.
  - A write's are three. `syntax(text, format, reason, index)` is reached by a write of a `String` alone, the one
    write whose text can be no pointer, and is handed the caller's own text, the same reference.
    `length(format, constraint, count, bound)` is reached by every write, of a pointer into a `StringBuilder` or a
    `byte[]`, of a caller's tokens and of a `String`, and is handed no value and no text: a pointer's text can be
    long, and it is not spelled to be handed, so a caller that would name the value in a message keeps it where it
    called the write. `unwritable(format, reason)` is reached by a write of a caller's tokens alone, where a token
    holds what no form spells, and is handed the reason and nothing of the value.
  - The library's own exceptions keep nothing of what they are handed. A refusal that answers null is a
    `NullPointerException`.
- **A write** appends the text that the same format reads back as the same pointer, and refuses where that read would
  refuse it. A pointer is always a pointer, so it is refused only for its length: one whose text is longer than the
  format's `maxLength`, or shorter than its `minLength`, is refused, and nothing is appended or written.
  `isWritable(pointer)` is true exactly where the write would write it, with no text made, nothing allocated and
  no refusal called; the refusal is where the constraint, the count and the bound are handed.
  `write(StringBuilder, String)` judges the text as `readString` does, and appends it as given, and
  `isWritable(text)` asks first, which answers what `isValid(text)` does. `write(StringBuilder, List)` writes a
  caller's tokens, decoded, as a `JsonPointerValue` is handed them. A token holding a lone surrogate has no text in
  either form, and no read hands one to a value function, so the write refuses it through the refusal's
  `unwritable`, before its length is judged; by default that is a `JsonPointerTextException`, an
  `IllegalArgumentException` and no `JsonPointerParserException`, whose `reason()` is `LONE_SURROGATE`.
  `isWritable(tokens)` asks first, and is false of such a token. It is the one value a write meets that the form
  cannot spell: a `JsonPointer` holds none, since `JsonPointer.of` refuses it, and every code point is spelled in
  both forms.
- **Every index is into the text as given**, from its start and not from a range's `from`, in either form, over a
  sequence and over octets, and from a start value. A write of a `String` is given no range, and its index is into the
  string. A write of a pointer or of tokens is refused for its length alone, which has no index.

What a write chooses: the text form writes a pointer's one text, `~` as `~0` and `/` as `~1`; the fragment form
writes the spelling with the fewest percent-encodings, in upper case, `~0` and `~1` as in the text, and every octet the
production does not admit encoded. The same pointer is the same tokens: a fragment read as `/%61` is written `/a`,
which reads back to the same pointer, and `readString` is the way to keep the spelling given.

So a pointer a format reads is one it writes, for every option but a bound on the text's length. The bound judges the
text, and a write chooses one spelling, which may be shorter than `minLength` though the text read was not. `/%61` is
read by a fragment format of a `minLength` of 4, and its pointer is written `/a`, two code points, which that format
refuses for `MIN_LENGTH`; the hub's `choice-length-limit` holds two such texts. The fewest encodings are the fewest
code points, so a `maxLength` never parts them, and the text form has one text of a pointer. `readString` with
`write(StringBuilder, String)` always goes both ways, keeping the spelling, and the length, read.

### What each removed method is now

| Removed | The call that replaces it |
|---|---|
| `JsonPointer.parse(text)`, and of a range and of octets | `JsonPointerFormat.STANDARD.readJsonPointer(text)`, and the same |
| `JsonPointer.tryParse(text)`, and the same | `JsonPointerFormat.STANDARD.tryReadJsonPointer(text)` |
| `JsonPointer.isValid(text)`, and the same | `JsonPointerFormat.STANDARD.isValid(text)` |
| `JsonPointer.parseFragment(text)`, `tryParseFragment`, `isValidFragment`, and the same | `JsonPointerFormat.FRAGMENT.readJsonPointer(text)`, `tryReadJsonPointer`, `isValid` |
| `JsonPointer.parser()` | `JsonPointerFormat.builder()` |
| `JsonPointer.fragmentParser()` | `JsonPointerFormat.builder().form(Form.FRAGMENT)` |
| `JsonPointerParser<JsonPointer>`, `JsonPointerParser.Builder` | `JsonPointerFormat`, `JsonPointerFormat.Builder` |
| `JsonPointerParser.parse(text)`, `tryParse`, `isValid` | `format.readJsonPointer(text)`, `tryReadJsonPointer`, `isValid` |
| `Builder.reading(value, refusal)` and `parser.parse(text)` | `builder.readRefusal(refusal)`, and `format.readValue(text, value)` |
| `parser.parse(text, start)`, and of a range and of octets | `format.readValue(text, start, value)`, and the same |
| `parser.tryParse(text)` of a value function | `format.tryReadValue(text, value)` |
| `JsonPointerRefusal<T>`, `JsonPointerRefusal.of(syntax, length)` | `JsonPointerFormat.ReadRefusal`, whose methods answer the exception to throw; a value in place of a refusal is `tryReadValue`'s empty |
| `JsonPointerRefusal.throwing()` | `JsonPointerFormat.ReadRefusal.throwing()`, the default |
| `pointer.writeText(builder)` | `JsonPointerFormat.STANDARD.write(builder, pointer)`, which holds the format's `maxLength` |
| `pointer.writeText(bytes, offset)` | `JsonPointerFormat.STANDARD.write(bytes, offset, pointer)` |
| `pointer.writeFragment(bytes, offset)` | `JsonPointerFormat.FRAGMENT.write(bytes, offset, pointer)` |
| `Builder.maxLength(int)` and `minLength(int)` | `Builder.maxLength(long)` and `minLength(long)` |
| `JsonPointerConstraintException.bound()`, an `int` | `bound()`, a `long` |

The format's own `violation(pointer)` and `violation(tokens)`, which this experiment added and no release held, are
`isWritable(pointer)` and `isWritable(tokens)`.

A write of a pointer longer than a format takes needs a format of a larger `maxLength`, up to the greatest. Past it no
format writes it; `text()` and `fragment()` give the pointer's own text in either form, of any length, which is no
format's write and is held to no bound.

## The caller's functions

The library scans and judges; the caller decides what is built, at each read. `readValue(text, value)` takes a
`JsonPointerValue<T>` and answers its `T`, and the format is the same for every value it is given, so one format serves
a pointer, a path of the caller's own and a node of a document alike. The refusals are the format's, on its builder.

A `JsonPointerValue` is a fold: given the value of the tokens so far and the next token's characters over a range, its
`token` returns the value after that token, and the read returns the last value. The first token is given the start
value, the value of the empty pointer. `readValue(text, start, value)` and its ranged and octet forms begin from the
`start` they are given, as the document a pointer is evaluated in. `readValue(text, value)` and
`tryReadValue(text, value)` begin from the value function's own `start()`, called once a read, so that a fold that
changes its value makes a new one for each read and the format holds none. `JsonPointerValue.of(start, token)` makes
one of two lambdas.

The whole text is judged before `start` or `token` is first called, so a refused text is never folded, and the
format's `ReadRefusal` answers the exception that is thrown instead, handed the reason and the index
`JsonPointerSyntaxException` would carry, or for a text past [the bound on its length](#the-bound-on-a-texts-length)
the constraint and its bound. `tryReadValue` answers a refusal empty itself, never calling the refusal.
`isValid` calls neither function.

A value function may not answer null: every read through it, `readValue` and `tryReadValue` alike, throws a
`NullPointerException` whose message is `the value function answered null`, so an empty `tryReadValue` always means a
refusal. What a fold answers is its last value. A null between tokens is passed on to the next, and the value function
may step from it; a null start is the caller's to give, and a read of the empty text from it throws. A node that is not there
is a value of the caller's own, as the example's `missing` is.

A token is handed decoded. Where it is written as it reads, with no escape and in the fragment no percent-encoding,
it is handed in place: the caller's own sequence, and the range where the token is in it, so nothing is copied. Any
other token is handed as a `String` made for it. Over octets, a token written as it reads in ASCII is handed as one
view of the caller's array, made once a read, whose every character is the octet of its value; the refusal is handed
the octets as the same kind of view, made only for a refusal. So one value function and one refusal serve every
input, text and octets alike.

Use it to evaluate a pointer as it is read, without building one. The document is the start value, given to each
read, so one format and one fold serve every document:

```java
Object missing = new Object();
JsonPointerValue<Object> step = JsonPointerValue.of(() -> missing, (node, token, start, end) -> switch (node) {
    case Map<?, ?> map -> {
        String key = token.subSequence(start, end).toString();
        yield map.containsKey(key) ? map.get(key) : missing;
    }
    case List<?> list -> {
        long index = JsonPointer.arrayIndex(token, start, end);
        yield index >= 0 && index < list.size() ? list.get((int) index) : missing;
    }
    case null, default -> missing;
});
Object found = JsonPointerFormat.STANDARD.readValue("/foo/1", document, step);
Object again = JsonPointerFormat.STANDARD.readValue(buffer, from, to, document, step);
Optional<Object> maybe = JsonPointerFormat.FRAGMENT.tryReadValue(fragment, document, step);
```

A refusal of the caller's can keep why a text was refused, which `isValid` does not give, and answer an exception
held, so that nothing is made for it ([below](#what-a-read-allocates)). Every refusal writes the holder, so the format
is one thread's:

```java
final class Why { Enum<?> code; int index = -1; }   // a JsonPointerSyntaxException.Reason, or a Constraint
Why why = new Why();
RuntimeException held = new IllegalArgumentException("refused", null) { };
JsonPointerFormat telling = JsonPointerFormat.builder().readRefusal(new JsonPointerFormat.ReadRefusal() {
    public RuntimeException syntax(CharSequence text, int from, int to, JsonPointerFormat format, Reason reason,
            int index) {
        why.code = reason;
        why.index = index;
        return held;
    }
    public RuntimeException length(CharSequence text, int from, int to, JsonPointerFormat format,
            Constraint constraint, long count, long bound) {
        why.code = constraint;
        return held;
    }
}).build();
```

`JsonPointerValue.pointer()` is the value function `readJsonPointer` reads with: a format reading with it builds the
pointer directly, and from a start value of its own the pointer of the start's tokens and then the text's. A null
start is the empty pointer to its first token; a read of the empty text from it throws, as with every value function.

## What a read allocates

Bytes allocated per call, for `/foo/0`, refused as `/foo/~2`, by `JsonPointerFormat.STANDARD` and
`JsonPointerFormat.FRAGMENT`. **Beyond the value** is what a successful call
allocates and drops: its bytes less those of the `JsonPointer` (24), its array of tokens (24) and the two tokens'
`String`s (48 each), 144 in all, built directly. A `tryRead`'s `Optional` (16 bytes) is counted beyond the value.
For a form that returns a `boolean`, the figure is everything it allocates. A thrown refusal is the exception, its
message and its stack trace, most of it the stack trace, which grows with the caller's stack: these were measured
with the read called from a frame 103 deep.

A text refused for its length, past 1,024 code points, allocates nothing but where it throws, and there 2,904: its
exception holds the bound and the count, each a `long`.

The text is read by index and never copied short of a token or a refusal, so a whole text, a range `[from, to)`, a
`CharSequence` that is not a `String` and a range of octets cost the same on success; each is measured.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `readJsonPointer`, a `String`, a range, a `StringBuilder` | `JsonPointer` (144) | 0 | 2,880 | |
| `tryReadJsonPointer` | `Optional<JsonPointer>` | 16: the `Optional` | | 0 |
| `isValid` | `boolean` | 0 | | 0 |
| `readJsonPointer(byte[], from, to)` | `JsonPointer` (144) | 0 | 2,896 | |
| `tryReadJsonPointer(byte[], from, to)` | `Optional<JsonPointer>` | 16 | | 0 |
| `isValid(byte[], from, to)` | `boolean` | 0 | | 0 |
| `FRAGMENT.readJsonPointer`, a `String`, a range of octets | `JsonPointer` (144) | 0 | 2,896, for `/foo/%2` | |
| `FRAGMENT.tryReadJsonPointer` | `Optional<JsonPointer>` | 16 | | 0 |
| `FRAGMENT.isValid`, a `String`, octets | `boolean` | 0 | | 0 |

A token that is not written as it reads is decoded through a buffer the read drops: `/a~1b/0` allocates 48 bytes
beyond its value, the `StringBuilder` its escape is read through, and the fragment `/c%25d/0` 24, the octets its
percent-encoding is read into. The empty pointer allocates nothing: it is `JsonPointer.EMPTY`.

A text beyond ASCII is judged with nothing allocated, a surrogate pair and octets of UTF-8 among them, and so is one
refused for a lone surrogate. Octets that are no UTF-8 are judged by ltr8-unicode-units, which answers the index of
the ill-formed sequence boxed: a refusal that does not throw allocates 16 bytes where that index is past 127.

A read with the caller's functions, in each form, each measured whole, ranged and over a `StringBuilder`, from the
value function's start and from one given. The fold returns the value it is given and its start a value it holds, and
neither captures anything. The refusal of a format built for the measure answers an exception it holds.

| Functions | On success | Refusal |
|---|---|---|
| `readValue(text, value)`, `readValue(text, start, value)`, of the text and of the fragment | 0 | 0, the exception held |
| the same over octets | 16, the view the tokens are handed in | 16, the view the refusal is handed |
| `tryReadValue(text, value)`, whole, ranged and over a `StringBuilder` | 16, the `Optional` | 0 |
| `readString` of a whole `String` | 0: the `String` given | 0, the exception held |

What is written into the caller's buffer allocates nothing: a format's `write` into a `byte[]`, and into a
`StringBuilder` with room for the text, of a pointer and of a `String`; `isWritable` of a pointer; and `textOctets`,
`fragmentOctets`, `size`, `token`, `arrayIndex` and the `text()` a pointer holds. A write of a caller's tokens copies
their list to an array once, 48 bytes for three, and so does `isWritable` of them; a write refused for its length
allocates only what its refusal makes.

These figures are the parser's of 1.0.0, measured on JDK 25.0.2 (Oracle HotSpot, 64-bit, arm64), with compressed
oops and class pointers and without compact object headers, which is the default to JDK 26 and which
`parseAllocation` sets on later JDKs, **in the interpreter** (`-Xint`). Every figure was the same on JDK 21, 24, 25
and 26. The format's reads were measured on JDK 21.0.12 to the same figures, and every figure is held as a ceiling
on JDK 21.0.12 and 27.0.1. The interpreter allocates exactly what the bytecode does, the same on every run; compiled
code only allocates less, because C2's escape analysis removes an object, such as the `Optional` a `tryRead`
returns, at some call sites and not at others. So each figure is the most a call allocates. On JDK 26 and later the
JDK's decoder, through which a token read from octets or from a fragment's percent-encoding is made, allocates a
`String` of its own and drops it, 24 bytes a token; the figures count it as the value's.

`FormatParseAllocationTest` holds every figure as a ceiling, and a figure of zero to zero: a call fails it only by
allocating more, since a figure guards against a regression and a JDK that allocates less has made none.
`./gradlew parseAllocation` runs it, and `build` runs that.

## Speed

Every read judges the whole text first, one character at a time, and only then walks its tokens, so a refused text
is never handed to a caller's function and a pointer's array is sized once. A token is copied only to become a
`String` of its own: in place, the fold copies nothing. A write into a `byte[]` counts its octets only where the
array's room from the offset could be short of the longest text the tokens might make. A write judges the length of
the text it would write first, which stops past the bound, so a pointer far past it costs no more than one at it.

The bound on a text's length costs a text of up to the bound in `char`s or octets nothing, since a code point is at
least one of either. Between that and twice the bound in `char`s, a `String` is counted by the JDK's own
`codePointCount`, and any other sequence is read as far as tells whether enough of its `char`s are pairs; octets are
read up to four times the bound, as far as tells.

Nanoseconds a call, of the parser of 1.0.0, whose reads and writes the format's are; the format was not timed.
Median of 14 timed runs over two JVMs, each entry in a JVM of its own, cycling through 1,024
distinct pointers of four tokens and 43 to 47 characters, such as `/definitions/address7/properties/street_name`,
JDK 25.0.2, Apple M3 Max, JIT warmed, with the JDK's nearest call beside each where it has one:

| | ns | The JDK's |
|---|---|---|
| `JsonPointer.parse`, a `String`, a range of one, or a `StringBuilder` | 59 / 59 / 60 | `String.split("/", -1)`, which reads no escape: 55 |
| `JsonPointer.tryParse` | 60 | |
| `JsonPointer.isValid`, a `String` / a `byte[]` | 19 / 23 | |
| `JsonPointer.parse(byte[], from, to)` | 124 | |
| a parser reading with a fold that keeps its value, `parse(text, start)`, a `String` / a `byte[]` | 38 / 47 | |
| `JsonPointer.parseFragment` / `isValidFragment` | 103 / 62 | |
| `arrayIndex`, a five-digit token | 7.8 | |
| `writeText` into a `byte[]` | 48 | `text().getBytes(UTF_8)` of a held text: 10 |
| `writeText` into a `StringBuilder`, the text not held / held | 39 / 6.8 | `append(text())`, not held: 44 |
| `fragment()` / `writeFragment` into a `byte[]` | 96 / 98 | |

A pointer read from octets makes each token's `String` through the JDK's decoder, about 11 ns a token, which is
where `parse(byte[], from, to)` spends what the fold over the same octets does not. `writeText` into a
`StringBuilder` appends the text a pointer holds, and otherwise writes it without making its `String`, so it is
never slower than `append(text())`. Where the text is held, `getBytes` writes it faster than `writeText` encodes
the tokens into the caller's array, at the cost of the array it returns.

## Building

```
scripts/fetch-suite.sh           # fetches the project's conformance suite, which the tests read
./gradlew build                  # compiles, generates the Javadoc and runs the tests
./gradlew publishToMavenLocal    # installs io.ltr8:ltr8-jsonpointer:1.0.1-SNAPSHOT in ~/.m2
```

The build compiles for Java 21 on whichever JDK runs it, 21 or later, and the tests run on that JDK. To test on
another, run the build with `JAVA_HOME` set to it.

The tests include the project's conformance suite, which `scripts/fetch-suite.sh` copies into `.suite/` at the hub
commit the file `SUITE_PIN` names: from a clone of the hub beside this repository, `../ltr8-jsonpointer`, when it holds
that commit, and otherwise from GitHub. Without it the tests fail, saying to run the script. The suite is at version 3
of the ltr8 case format: every case is run and none skipped, each read and each write of a format, under the case's
options, judged with its reason and index or its constraint, count and bound.

## Issues and contributions

Every port of the project answers the same questions, and the ports agree on a version's `MAJOR.MINOR`, which means the
same answers in each, but for the
[differences the hub lists](https://github.com/ltr8-io/ltr8-jsonpointer/blob/main/docs/differences.md). The patch is
each port's own: a fix to that port alone, which changes no answer the suite asks for and moves no other port's number.
The project's conformance suite at version `MAJOR.MINOR` is the hub at the tag `vMAJOR.MINOR.0`.

A problem with this library, or with the project, is reported at the hub's
[issues](https://github.com/ltr8-io/ltr8-jsonpointer/issues), whichever port it concerns. Pull requests are not accepted
here: the ports must answer alike, so a change is made by the project across every port at once, from an issue at the hub,
which a pull request to one port cannot do. The hub's
[CONTRIBUTING.md](https://github.com/ltr8-io/ltr8-jsonpointer/blob/main/CONTRIBUTING.md) gives the policy in full.

## Origin

ltr8-jsonpointer is written for [TSON](https://tson.io) (Typed Schema Object Notation), whose tree of values is addressed by
JSON Pointers. It knows nothing of TSON and is useful without it.

## Licence

Copyright (c) 2026, [Litterat Pty Ltd](https://litterat.io).

Apache License 2.0; see [LICENSE](LICENSE).
