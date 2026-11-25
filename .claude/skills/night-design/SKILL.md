---
name: night-design
description: SafeDrive's "Night" design language for Android Compose screens - color tokens with checked WCAG contrast, Rubik font, 24dp corners, shared components (NightCard, PrimaryButton, StatusRow...), the safe drive-screen rules, RTL and touch targets. Use whenever building or changing any screen, dialog or component in app/src/main/java/com/safedrive/ui/.
---

# Night design language

Every screen in `ui/` uses this. Don't hard-code colors, font sizes or corners in a screen: take them
from `ui/theme/` and `ui/components/`. If something is missing, add a token or component there.

## Where it lives

| File | What |
| --- | --- |
| `ui/theme/NightTheme.kt` | `Night` color tokens, `Rubik`, typography, shapes, `NightTheme {}` (forces RTL), `LocalReduceMotion` |
| `ui/theme/NightIcons.kt` | Icons missing from the core set (`Waves`, `Mic`, `Stop`, `Car`) as vectors. Others: `Icons.Filled.*` / `Icons.AutoMirrored.Filled.*` (material-icons-core, no extended set) |
| `ui/components/NightComponents.kt` | `NightCard`, `PrimaryButton`, `SecondaryButton`, `StatusChip`, `StatusRow`, `NightSwitchRow`, `SectionTitle`, `BodyText`, `HintText` |
| `ui/DriveScreen.kt` | `TalkOrb`, `DriveModeScreen`, `DriveScreen` |
| `ui/DriveUi.kt` | Drive-screen words per voice state (pure, unit-tested) |
| `res/font/rubik.ttf` | Rubik variable font (Google Fonts, OFL: `app/licenses/Rubik-OFL.txt`) |
| `res/values/themes.xml` | `Theme.SafeDrive`: window background = `Bg`, so nothing flashes white |

Wrap every `setContent` in `NightTheme { ... }`. It provides the Material color scheme, Rubik,
shapes, a `Bg` surface with `Text` content color, and `LayoutDirection.Rtl` on every device.

## Tokens

| Token | Hex | Use |
| --- | --- | --- |
| `Night.Bg` | `#0B1220` | Screen background |
| `Night.Surface` | `#141E33` | Cards, buttons, dialogs |
| `Night.Border` | `#22304D` | Subtle card border (decoration only) |
| `Night.Text` | `#E6EDF7` | Main text |
| `Night.TextMuted` | `#9AA9C1` | Secondary text, switch border when off |
| `Night.Accent` | `#2DD4BF` | Turquoise: primary buttons, the talk orb, checks, section titles |
| `Night.OnAccent` | `#052E29` | Text and icons on turquoise |
| `Night.Danger` | `#F87171` | Missing permission rows, "delete all data" |

**Contrast (WCAG, checked):**

| Pair | Ratio |
| --- | --- |
| Text on Bg | 15.9 |
| Text on Surface | 14.1 |
| TextMuted on Bg | 7.9 |
| TextMuted on Surface | 7.0 |
| OnAccent on Accent | 7.9 |
| Accent on Surface | 8.9 |
| Danger on Surface | 6.0 |

`Border` (1.3 on Surface) is never the only thing that marks a control. A new color must pass 4.5:1
for text and 3:1 for UI parts; check it before adding it.

## Type and shape

- **Font:** Rubik 400 / 500 / 600 / 700 through `MaterialTheme.typography`. Don't set `fontSize` in a screen.

  | Style | Size and weight | Use |
  | --- | --- | --- |
  | `displaySmall` | 32 / 700 | The big word on the drive screen |
  | `headlineLarge` | 28 / 700 | Screen titles, the orb word |
  | `headlineMedium` | 24 / 600 | |
  | `titleLarge` | 22 / 600 | Card titles |
  | `titleMedium` | 18 / 600 | Row titles, section titles |
  | `bodyLarge` | 18 | Body text |
  | `bodyMedium` | 16 | Hints |
  | `labelLarge` | 18 / 600 | Buttons |
  | `labelMedium` | 14 / 500 | Chips, step counter |

- **Corners:** 24dp for cards and buttons, `CircleShape` for chips. The logo square is 18dp.
- **Spacing:** 20dp screen padding, 16dp between cards, 12dp inside a card.

## Components

- `NightCard {}`: Surface, 1dp Border, 24dp corners, 20dp padding, 12dp spacing.
- `PrimaryButton(text, onClick, icon?, enabled, height)`: turquoise with OnAccent text. 56dp by default, 64dp for the main action of a step, 76dp on the drive screen (`DriveButtonHeight`, SPEC 5). One per area.
- `SecondaryButton`: Surface with a TextMuted border. For the second action, "לתקן", "החלפה".
- `StatusChip(text)`: pill with a turquoise dot ("מחובר לרכב", "ידני").
- `StatusRow(icon, title, value, ok, actionLabel?, onAction?)`: ok shows a turquoise check. Not ok shows a red icon and value, with an action (usually "לתקן").
- `NightSwitchRow(label, checked, tag, onChange)`: the whole row toggles. Turquoise when on, TextMuted border when off.
- Dialogs: plain `AlertDialog`, which picks up Surface and 24dp corners from the theme. Buttons are `TextButton` with min 48dp: Accent for confirm, TextMuted for dismiss, Danger for destructive.

## Drive screen rules (safety first, SPEC 5)

- **State only, never message content.** No sender names, no message text. Up to 3–4 words per line (`DriveUiTest` checks this).
- **Layout, top to bottom:**
  - "מצב נהיגה" and a `StatusChip`.
  - `TalkOrb`.
  - A hint line (TextMuted) and one big line (`displaySmall`).
  - The dialog phase (`DrivePhase`) replaces the hint and big line: "לשלוח?" + "כן / לא", "נשלח ✓", "אין קליטה". The last two stay 2 s (`DriveUi.shownPhase`). Never a send button.
  - Two 76dp buttons (SPEC 5): "עצור" (primary, disabled while idle) and "יציאה" (secondary, closes the screen; Drive Mode stays on).
- **A tap anywhere in the middle = start listening.**
- **`TalkOrb`:** a 240dp turquoise circle with an icon and the state word.

  | State | Look |
  | --- | --- |
  | Idle | Dimmed (Accent at 18%), Text-colored content, no motion |
  | Listening | Two rings grow 30% and fade, 2.4 s cycle, half a cycle apart |
  | Thinking | A 90° arc turns around the circle, 1.6 s per turn |
  | Speaking | Four sound bars |

  With system animations off (`LocalReduceMotion`), every state is still.

## Always

- **System bars:** the app is edge-to-edge (targetSdk 35). `NightTheme` pads its content clear of
  the status bar, the navigation bar and the camera cutout (`SystemBarsTest`). Never skip
  `NightTheme`, and don't add inset padding in a screen.
- **RTL:** `NightTheme` forces it. Use `Icons.AutoMirrored.*` for arrows. Use start / end, never left / right.
- **Touch targets:** at least 48dp. Main actions 56–64dp. Drive-screen buttons 76dp.
- **Text:** Hebrew, short. Decorative icons get `contentDescription = null` when the text next to them says the same thing.
- **Stateless screens:** a `XxxScreen(...)` / `XxxContent(...)` composable with values and callbacks, plus a Compose UI test in `androidTest/ui/`. The activity only wires state and permissions.
- **Logic:** none in `ui/`. Call the existing `system/` and `contract/` APIs; never `voice/` or `brain/` directly.
