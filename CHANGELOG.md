# Changelog

What each version of `ltr8-jsonpointer` changed. Its `MAJOR.MINOR` is the project's, the same in every
port; its patch is this port's own.

## Unreleased

- Added (ltr8-io/ltr8-jsonpointer#42): `JsonPointerParserException`, sealed over `JsonPointerSyntaxException` and
  `JsonPointerConstraintException`, which now extend it; a caller catches it and switches over the two with no
  `default`, or catches `IllegalArgumentException` as before. A new kind is a change a caller sees.
- Added (ltr8-io/ltr8-jsonpointer#42): `JsonPointerConstraintException.bound()`, the figure of the `minLength` or
  `maxLength` that refused the text, which was in the message alone.
- Changed (ltr8-io/ltr8-io-standards#77): no refusal declares a `serialVersionUID`. Refusals are not meant to be
  serialized; no serialized form is kept between versions.

**What breaks** (ltr8-io/ltr8-jsonpointer#37): a parser's builder binds the value function and the refusal, and a
parser takes them nowhere else. `JsonPointerParser<T>` is generic in what it returns; `JsonPointer.parser()` and
`fragmentParser()` are a `JsonPointerParser.Builder<JsonPointer>`, and `reading(value, refusal)` makes either a
`Builder<U>`. A caller that passed the two functions to a parse, or bound them in a reader, builds a parser with
them once and parses with it, giving the start value to the parse; a `JsonPointerValue` lambda becomes
`JsonPointerValue.of(start, token)`:

```java
T t = JsonPointer.parse(text, start, value, refusal);       // or: JsonPointer.reader(value, refusal).read(text, start)
T t = JsonPointer.parser().reading(value, refusal).build().parse(text, start);
```

- Removed: `JsonPointer.parse` and `parseFragment` of `(text, start, value, refusal)`, of
  `(text, from, to, start, value, refusal)` and of `(byte[], from, to, start, value, refusal)`, and the same three on
  `JsonPointerParser`.
- Removed: `JsonPointer.reader`, `JsonPointer.fragmentReader`, `JsonPointerParser.reader` and `JsonPointerReader`.
- Added: `JsonPointerParser.Builder.reading(JsonPointerValue, JsonPointerRefusal)`, and
  `JsonPointerParser.parse(CharSequence, Object)`, `parse(CharSequence, int, int, Object)` and
  `parse(byte[], int, int, Object)`, which fold from the start value given.
- Added: `JsonPointerValue.start()`, the start of a parse given none, called once a parse; `JsonPointerValue.of`
  and `JsonPointerValue.TokenFunction`, since `JsonPointerValue` is no longer a functional interface; and
  `JsonPointerValue.pointer()`, the value function of the default.
- Changed: a parser's `parse` returns `T` and its `tryParse` an `Optional<T>`, which folds with the bound value
  function and answers a refusal empty without calling the bound refusal. `JsonPointer.parse`, `tryParse`, `isValid`
  and their fragment forms are unchanged.

**What breaks** (ltr8-io/ltr8-jsonpointer#31): every method of a refusal is required, and a refusal holds
nothing of the text. Compile again; where a lambda was given as a `JsonPointerRefusal`, give
`JsonPointerRefusal.of(syntax, length)`, which takes one function for each kind; a class that implements
`JsonPointerRefusal` implements `length`. A caller that showed the refused text from a message quotes the text
it passed itself, with ltr8-unicode-units' `Quote.of`.

- Changed: `JsonPointerRefusal.length` has no default, which threw, and `JsonPointerRefusal` is no longer a
  functional interface, since a lambda of `syntax` alone threw `JsonPointerConstraintException` for a text past
  the bound every parser has.
- Added: `JsonPointerRefusal.of`, `JsonPointerRefusal.SyntaxFunction` and `JsonPointerRefusal.LengthFunction`.
- Changed: no message of `JsonPointerSyntaxException` or `JsonPointerConstraintException` quotes the text. A
  message states the reason and the index, or the bound. No public member is removed: neither exception had an
  accessor of the text.

The first release. It reads and writes the JSON Pointers of RFC 6901. It depends on
ltr8-unicode-units 1.0.0, by which it counts a text's code points against its length bounds and judges
them. A refusal holds nothing of the text, and is safe to log.
