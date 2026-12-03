# Reference spec — section downloading in the browser

Five pasted screenshots, all 720 × 1600 px (360 × 800 dp at 2×): a phone
browser showing two YouTube-cutting sites. `https://ytcutter.link/` refused
connections from Misty OS (`ERR_CONNECTION_CLOSED`), so every value below is
measured from the images with `misty-image.py info / pixel / crop`.

They are **web tools, not iOS apps**. What is worth matching is their
interaction model — watch, mark start, mark end, see duration, download —
inside Footage Bench's existing iOS design language. Their teal/blue web
buttons, square borders and browser chrome are deliberately not copied.

## Image map

| File | Screen | State |
|---|---|---|
| `pasted-2026-12-02-194830.png` | ytcutter.link | video loaded, playing at 0:10, no marks |
| `pasted-2026-12-02-194839.png` | ytcutter.link | paused at 5.8 s, no marks |
| `pasted-2026-12-02-194848.png` | ytcutter.link | player at 0:00, current time empty |
| `pasted-2026-12-02-194859.png` | tubepilot.ai | fetching details, Start 0:00 / End 1:00 |
| `pasted-2026-12-02-194907.png` | tubepilot.ai | scrolled to quality + Clip Video |

## Shared measurements (720 × 1600 reference px → dp at 2×)

| Element | x,y | w×h (px → dp) | Colour | Radius |
|---|---|---|---|---|
| Page background | 0,252 | 720 → 360 dp wide | `#FFFFFF` | — |
| Outer margin | 19–22 | ~10 dp | — | — |
| Site header (ytcutter) | 0,171 | 720×80 → 360×40 dp | `#222222` | 0 |
| URL input | 19,410 | 501×76 → 250×38 dp | `#FFFFFF`, 1 px `#E1E1E1` | 8 px → 4 dp |
| Teal action button | 542,404 | 144×82 → 72×41 dp | `#4ACAA8` | 8 px → 4 dp |
| Player (video) | 17,615 | 686×468 → 343×234 dp | `#000000` | 0 |
| Section label | 30,1183 | cap ~14 px → 7 dp | `#777777` | — |
| Numeric box | 100,1218 | 100×92 → 50×46 dp | `#FFFFFF`, `#E1E1E1` border | 8 px → 4 dp |
| Nudge button `<` `>` | 30,1213 | 60×92 → 30×46 dp | `#E1E1E1` | 8 px → 4 dp |
| Mark start/end button | 19,1305 | 131×75 → 65×37 dp | `#4ACAA8`, white text | 8 px → 4 dp |
| Disabled button | 20,1427 | 122×76 → 61×38 dp | `#E1E1E1`, `#FFFFFF` text | 8 px → 4 dp |
| Placeholder text | — | — | `#B0B0B0`, italic | — |

Derived: 10 dp page margin, 8–10 dp gap between controls, 4 dp radius,
37–46 dp control heights, 72–84 px (36–42 dp) panel labels.

## Image 194830 — ytcutter, video playing

| Element | x,y | w×h | Colour | Type |
|---|---|---|---|---|
| Player controls/title | inside player | — | white on black | 16–18 dp semibold |
| Current time label | 30,1190 | text | `#888888` | 14 dp regular |
| Current time value | 100,1240 | 50×46 dp box | `#666666` | 18 dp regular |
| Start / end labels | 320,1197 / 1257 | text | `#888888` | 14 dp |
| Start / end values | 450,1165 / 1230 | 70×46 dp | `#B0B0B0` italic on white | 16 dp |
| Duration label | 320,1375 | text | `#888888` | 14 dp |
| Preview / download | 20,1434 / 183,1434 | 61 / 93×32 dp | `#E1E1E1` disabled | 14 dp bold |

Reading: a live current-time readout, ± nudge buttons, two capture buttons,
and two read-only boxes that fill in once captured. Download stays disabled
until both ends exist.

## Image 194839 — ytcutter, paused, no marks

Same geometry. `current time` shows one decimal (`5.8`); start, end and
duration stay `not set`/empty. The large player is the primary object on the
screen; the numeric controls are secondary and sit directly below it.

## Image 194848 — ytcutter, player at 0:00

No decimal until playback starts; time box is empty. `preview` and `download`
are disabled. Confirms: show empty rather than fake values.

## Image 194859 — tubepilot, start/end form

| Element | x,y | w×h | Colour | Radius |
|---|---|---|---|---|
| Card | 20,450 | 680×… → 340 dp wide | `#FFFFFF` on `#F7F9FC` | 12 dp |
| Card border | — | 1 px | `#E6E9EF` | — |
| Card title "Clip Settings" | 56,570 | — | `#1F2430`, 20 dp semibold | — |
| Field label | 56,700 | — | `#4A5772`, 16 dp semibold | — |
| Time input | 56,706 | 604×120 → 302×60 dp | `#FFFFFF`, 1 px `#E1E5EC` | 0 (square) |
| Field value | centred | — | `#1F2430`, 16 dp | — |
| Helper text | 56,930 | — | `#8A94A6`, 13 dp | — |
| Range track | 64,1245 | 556×8 px → 278×4 dp | `#E5E9F0` | full |
| Range handle | 92,1237 | 40×40 px → 20 dp | `#FFFFFF`, shadow | circle |
| Slider caption | 220,1315 | — | `#8A94A6`, 13 dp | — |
| Clip duration | 120,1480 | — | `#1F2430`, 17 dp semibold | — |
| Quality select | 90,1725 | 280×90 → 140×45 dp | `#F7F9FC` floor, 1 px border | 8 dp |
| Clip Video button | 56,1990 | 254×94 → 127×47 dp | `#2F6BFF`, white 15 dp semibold | 8 dp |

## Image 194907 — tubepilot, scrolled

Confirms live update pattern: selected range sits at the far left
(0:00, handle at the track start), end time `1:00`, `Clip duration: —`
until a range is chosen, quality select 720p, primary button always visible
below the settings card.

## What Footage Bench takes from this

1. **Mark start / mark end while the video plays**, with a live one-decimal
   position — the core of ytcutter's flow.
2. **Duration is a first-class readout** between start and end.
3. **Empty means empty**; never invent a range the user did not choose.
4. **Download is the single primary action**, disabled until the input is valid.
5. Keep the app's own iOS tokens (grouped cards, 44 dp targets, 10–12 dp
   radii, system label/secondary/tertiary colours). Do not adopt the web
   tools' 4 dp rectangles, teal/blue buttons or browser chrome.
