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

## Access and keyboard

Contrast is measured, not eyeballed, against the background each token sits on:

| Token | On base | On raised |
| --- | --- | --- |
| text `#EDE8DF` | 15.8:1 | 14.8:1 |
| muted `#9A948A` | 6.4:1 | 6.0:1 |
| faint `#8F897F` | 5.6:1 | 5.2:1 |

The light theme mirrors this: text 15.6:1, muted 5.3:1, faint 5.0:1. Every value
clears 4.5:1, including the 12px metadata that used to sit at 3.4:1.

Keyboard is a first-class input:

| Key | Action |
| --- | --- |
| Space | play or pause |
| Ctrl + Right | next track |
| Ctrl + Left | previous track |
| Escape | close the queue or lyrics panel |

The handler runs after focused children, so typing a space in the search field
types a space. Focus is drawn: buttons and nav items take a 1dp accent outline
when focused, because the app had removed the default indication to keep the
hover state quiet. Icon-only controls carry a content description, so they are
not unnamed to assistive tools.

## Deliberate omissions

No emoji, no gradients, no drop shadows, no glassmorphism, no bento grid, no
three-card feature rows, no sparkle icons, no animated arrows. Icons are drawn
on a 24-unit grid at one stroke weight so the set reads as one hand.
