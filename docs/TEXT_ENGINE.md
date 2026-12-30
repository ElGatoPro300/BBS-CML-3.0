# Text engine

Subtitles and the Label form share one text engine. It aims at what the text of a video editor can do, and draws a text without a style exactly as before.

## Layers

- **Domain** (`mchorse.bbs_mod.text.style`, no Minecraft): `TextStyleField` describes one property (its ID, kind, limits and group); the value that stores it, its control and its track are made from it. `TextStyle` is the look at one moment. `TextCodes` reads the formatting codes. `TextLayout` places each letter: lines, wrapping, alignment, Arabic shaping and right-to-left order.
- **Client** (`mchorse.bbs_mod.text.render`): `ITextArt` is a text that was laid out, and all that the passes of a label know of it. `PlainTextArt` gives the lines to the game; `StyledTextArt` draws letter by letter. Each letter is still a quad of a font atlas, so glints, outlines, dissolves and shader packs treat it as text.

## Strokes, shadows and backgrounds

`TextLayer.of(style)` is the list of shapes behind the letters, from the back to the front. Each stroke is around the one before it. `GlyphEffects` keeps the letters of a font grown and blurred by an amount (`GlyphPixels` reads a letter back once, `GlyphMask` does the maths) and lets go of the ones that are not used for some seconds. A gradient only changes the color of the vertices (`GradientConsumer`), so the passes that draw the letters again are not aware of it.

A label has its own outline and shadow since before: they are its first stroke and its first shadow (`LabelLayers`). The outline is still made of copies of the text unless `stroke_round` is on.

Known limits: translucent strokes of letters that touch each other are darker where they overlap, and the random letters of an obfuscated text have the strokes of the real ones.

## Looks of some letters

`TextSpans` are ranges of the written text (with its formatting codes) that have their own font or properties of `TextStyleFields.LETTER`, over the style of the text and over the codes. They have no track. `UITextSpans` edits the ones of the selection of a text area, and every write of the text goes through `UITextSpans.writeText`, which moves the ranges with `TextSpans.edit` so that they stay on their letters. Strokes, shadows and gradients are of the whole text.

## Saved styles

`TextStyleLibrary` keeps them by name in `text_styles.json` of the settings of the library. A text has the name of its style (`TextStyleLink`) and a copy of its values, so it needs no library to be drawn and other players see it as it was saved. `update` writes the copy again when the style changed; `publish`, called only by the editor of the text, puts what the user changed into the style. The keyframes of a text win over its style: a label through its runtime values, a subtitle through any track with more than one keyframe. The size is not part of a style.

## Subtitle files

`mchorse.bbs_mod.text.subtitle` reads and writes SRT and WebVTT. Tags become looks of the letters (`TextSpans`) and are written back from them. `SubtitleClips` turns each subtitle of a file into a clip, all on a free layer over the rest and with the look of the picked subtitle, and lists the clips for `UISubtitlesOverlayPanel`, where texts and times are edited together.

## Motion

`TextMotion` says where each letter is at one moment (transform, opacity and color), from the properties of the groups `motion` and `karaoke` and a `TextTime`. `StyledTextArt` applies it to the letters, their strokes, shadows and lines, and never lays the text out again for it.

- The parts of the text (letters, words or lines) enter and leave one after the other; `motion_overlap` says how much of each one happens at once with the next one.
- A subtitle takes its time from its clip. The highlight goes along all of it unless its timing is manual, and then keyframes of `karaoke_progress` follow the voice.
- A label has no time of its own: `motion_in_progress`, `motion_out_progress` and `karaoke_progress` are animated with keyframes.
- The box behind a text does not move with the letters.

## Rules

- A text whose style is plain goes through `PlainTextArt` (label) or the old path (subtitle): existing films must not change.
- Units are pixels of the font: a letter is 7 high over its baseline.
