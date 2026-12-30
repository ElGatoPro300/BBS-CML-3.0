# Text engine

Subtitles and the Label form share one text engine. It aims at what the text of a video editor can do, and draws a text without a style exactly as before.

## Layers

- **Domain** (`mchorse.bbs_mod.text.style`, no Minecraft): `TextStyleField` describes one property (its ID, kind, limits and group); the value that stores it, its control and its track are made from it. `TextStyle` is the look at one moment. `TextCodes` reads the formatting codes. `TextLayout` places each letter: lines, wrapping, alignment, Arabic shaping and right-to-left order.
- **Client** (`mchorse.bbs_mod.text.render`): `ITextArt` is a text that was laid out, and all that the passes of a label know of it. `PlainTextArt` gives the lines to the game; `StyledTextArt` draws letter by letter. Each letter is still a quad of a font atlas, so glints, outlines, dissolves and shader packs treat it as text.

## Rules

- A text whose style is plain goes through `PlainTextArt` (label) or the old path (subtitle): existing films must not change.
- Units are pixels of the font: a letter is 7 high over its baseline.
