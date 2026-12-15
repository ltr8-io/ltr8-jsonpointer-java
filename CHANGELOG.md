# Changelog

What each version of `ltr8-jsonpointer` changed. The versions are the project's, the same in every
port.

## Unreleased

**What breaks** (ltr8-io/ltr8-jsonpointer#31): every method of a refusal is required, and a refusal holds
nothing of the text. Compile again; where a lambda was given as a `JsonPointerRefusal`, give
`JsonPointerRefusal.of(syntax, length)`, which takes one function for each kind; a class that implements
`JsonPointerRefusal` implements `length`. A caller that showed the refused text from a message quotes the text
it passed itself, with ltr8-unicode-units' `Quote.of`.

- Changed: `JsonPointerRefusal.length` has no default, which threw, and `JsonPointerRefusal` is no longer a
  functional interface, since a lambda of `syntax` alone threw `JsonPointerConstraintException` for a text past
  the limit every parser has.
- Added: `JsonPointerRefusal.of`, `JsonPointerRefusal.SyntaxFunction` and `JsonPointerRefusal.LengthFunction`.
- Changed: no message of `JsonPointerSyntaxException` or `JsonPointerConstraintException` quotes the text. A
  message states the reason and the index, or the limit. No public member is removed: neither exception had an
  accessor of the text.

The first release. It reads and writes the JSON Pointers of RFC 6901. It depends on
ltr8-unicode-units 1.0.0, by which it counts a text's code points against its length limits and judges
them. A refusal holds nothing of the text, and is safe to log.
