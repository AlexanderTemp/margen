# Recraft brief: Margen

Use the same **Basic month ($12, 1000 credits)** as the Praxis mascot: that brief needs about 600 credits and
this one about 100. Prices and rights are explained, with sources, in `praxis_android/docs/recraft.md`.
**Pay before generating anything final**: free images are public and not for commercial use.

## Order

1. **Logo** (8 tries × 4 credits). `docs/logo.svg` is the working version, already used by the app: improve on it
   or keep it.
2. **Style**: create a V4 *Vector* style from the chosen logo and the palette below.
3. **Illustrations** (3 pieces × 5 tries × 4 credits) with that style.

## Palette

| Use | Colour |
|---|---|
| Background, main colour | `#155DFC` |
| Pages | `#FFFFFF`, shade `#DCE7FF` |
| Highlighter | `#FFC53D` |
| Dark lines | `#131316` |

## Logo

The idea: an open book whose two pages form an **M**, with one highlighted line on the right page.

> App icon symbol: an open book seen from the front, its two white pages slanting down to the centre so that
> together they form the letter M, one short amber highlighter stroke on the right page. Flat vector, bold
> geometric shapes, rounded corners, no outlines, no gradients, no shadow, no text, centred on a solid blue
> #155DFC background, generous margin.

Alternatives, changing only the subject:

> A single white page with a folded corner and a wide amber line along its left margin.

> The letter M drawn as one continuous amber highlighter stroke over a white page.

Accept it if it reads at 24 px, works in one colour (Android themed icons), has at most five shapes, and keeps
everything inside the central 61 % of the canvas, because Android crops the rest.

## Illustrations

Square, 1024 × 1024, no text, transparent background. Add to every prompt: *flat vector, clean geometric shapes,
rounded corners, no outlines, no gradients, blue #155DFC, white and amber #FFC53D.*

| File | Where | Subject |
|---|---|---|
| `welcome` | First screen | A small shelf with a few books, one leaning, an amber ribbon hanging from it |
| `empty_library` | Folder without books | An empty shelf with one bookend and a small plant |
| `sync` | Wi-Fi sync | Two phones facing each other with an open book passing between them |

## Bringing them in

Export real SVG, import as vectors into `app/src/main/res/drawable`, and record them in `THIRD_PARTY.md`.
The logo replaces `ic_foreground.xml`, `ic_monochrome.xml` and `docs/logo.svg`.
