# Design notes

The interface is a dark room with the record sleeve lit. Everything else is
quiet: one accent colour, hairline rules instead of boxes, and type doing the
work that borders usually do.

## Palette

| Token | Dark | Use |
| --- | --- | --- |
| base | `#0E0E10` | window background |
| raised | `#16161A` | transport bar, nav rail, cards |
| overlay | `#1D1D22` | current row, hover on dark |
| line | `#2A2A30` | hairlines, field borders |
| text | `#EDE8DF` | primary text (warm paper, not white) |
| muted | `#9A948A` | secondary text |
| faint | `#6B6660` | metadata, labels |
| accent | `#C9714A` | ember: playing row, primary button, seek fill |
| positive | `#8AA08C` | matched / connected |

A light palette mirrors the same roles on paper (`#F6F2EA`). There is no
gradient, no glow, and no second accent.

## Type

- **Serif** for titles and the wordmark: it carries the "record shop" register.
- **Sans** for interface text at 12 to 14px, because it must stay legible at
  small sizes.
- **Monospace** for time codes and counts, so digits do not jitter as the
  clock advances.

Labels are uppercase at 10px with 1.1px tracking. Body copy is never uppercase.

## Layout

- 126px nav rail, content, 340px side panel, 84px transport bar.
- Rows are 52px tall with the number in a fixed 38px column, so the eye can
  scan a column of titles without the numbers drifting.
- Dividers are 1px at `line`; cards use 8px radius, controls 6px, pills 4px.
- Empty states are one sentence plus one action, left-aligned, never centred in
  a box with an illustration.

## Motion

| Use | Duration | Curve |
| --- | --- | --- |
| hover, selection, icon state | 160ms | cubic-bezier(0.2, 0, 0, 1) |
| panel enter/exit | 240ms | same, decelerating |
| lyrics scroll | platform | follows the active line |

Entrances decelerate, exits accelerate. Reduced motion sets every duration to
zero rather than swapping animations, so nothing moves for users who asked for
stillness.

## Deliberate omissions

No emoji, no gradients, no drop shadows, no glassmorphism, no bento grid, no
three-card feature rows, no sparkle icons, no animated arrows. Icons are drawn
on a 24-unit grid at one stroke weight so the set reads as one hand.
