---
name: safedrive-design
description: Short UI rules for SafeDrive screens, taken from the Night theme in the code - colors, font, spacing, buttons, Hebrew RTL, big touch targets and minimal text while driving. Use when building, changing or reviewing any screen, dialog or component in app/src/main/java/com/safedrive/ui/.
---

# SafeDrive design rules

The quick rules. The code is the source of truth (`ui/theme/NightTheme.kt`,
`ui/components/NightComponents.kt`). For contrast ratios, all components and the orb animation, load
`night-design`. If a token changes, update both skills.

## Colors

Dark only. Use `Night.*`, never a hex value in a screen.

| Token | Hex | Use |
| --- | --- | --- |
| `Bg` / `Surface` | `#0B1220` / `#141E33` | Screen / cards, dialogs, secondary buttons |
| `Text` / `TextMuted` | `#E6EDF7` / `#9AA9C1` | Main / secondary text |
| `Accent` / `OnAccent` | `#2DD4BF` / `#052E29` | Main action, active state / text on it |
| `Danger` | `#F87171` | Missing permission, destructive action |
| `Border` | `#22304D` | Decoration, disabled button. Never the only cue |

## Font

Rubik, only through `MaterialTheme.typography`. Never set `fontSize` in a screen.

- Drive screen big line: `displaySmall` (32 bold). Orb word and screen titles: `headlineLarge` (28 bold).
- Card title: `titleLarge` (22). Row or section title: `titleMedium` (18).
- Body: `bodyLarge` (18). Hint: `bodyMedium` (16). Button: `labelLarge` (18). Chip: `labelMedium` (14).

## Spacing and shape

- 20dp screen padding, 16dp between cards, 20dp padding and 12dp gaps inside a card (`NightCard`).
- 24dp corners on cards, buttons and dialogs. `CircleShape` for chips and the orb.
- `NightTheme` already pads for the system bars. Don't add inset padding.

## Buttons and touch targets

- `PrimaryButton` (turquoise) for the one main action in an area, `SecondaryButton` for the rest.
- **Drive screen: at least 76dp (`DriveButtonHeight`).** The orb is 240dp, and the whole middle area is tappable.
- Other screens: 56dp by default, 64dp for the main action of a step, never below 48dp.

## Hebrew and RTL

- Wrap every `setContent` in `NightTheme {}`. It forces RTL on every device.
- Use start / end, never left / right. Arrows come from `Icons.AutoMirrored.*`.
- UI text is short, simple Hebrew.

## While driving

- **State only. Never a sender name or message text on the drive screen.**
- 3-4 words per line at most. Words come from `DriveUi.labels` (`DriveUiTest` checks them).
- "לשלוח?" is answered by voice only. Never add a send button.
- Nothing to read, scroll or type. With system animations off (`LocalReduceMotion`), states stay still.

## Before you finish

- [ ] No hard-coded style (expect no output): `grep -rnE 'fontSize|Color\(0x' app/src/main/java/com/safedrive/ui --include=*.kt | grep -v /theme/`
- [ ] The screen is stateless (values and callbacks) and has a Compose test in `androidTest/.../ui/`.
- [ ] `./gradlew testDebugUnitTest lint` passes.
