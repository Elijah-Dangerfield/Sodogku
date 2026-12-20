# Store listing

Release copy lives in [description.txt](../../store/en-US/description.txt),
[short_description.txt](../../store/en-US/short_description.txt) and
[release_notes.txt](../../store/en-US/release_notes.txt). The description is shared by
Google Play and the App Store. The short description is for Play.

The English listings on both stores were checked on December 20, 2026. The next release
replaces the description below; the live iOS 0.4.2 description stays unchanged until its
next editable version. Keep titles and keywords as they are.

## 1. Names and short copy

| Field | Value | Limit |
|---|---|---|
| Play title | `Sodogku: Dog Logic Puzzle` | 30 |
| App Store name | `Sodogku` | 30 |
| App Store subtitle | `Sudoku rules, zero numbers` | 30 |
| Play short description | `A logic puzzle with no numbers. Work out where every dog belongs.` | 80 |
| App Store promotional text | `A new board every day, the same one for everybody.` | 170 |

The short description and promotional text already say what the game does, so they are
unchanged. The release files do not set the app name, subtitle or keyword field.

## 2. App Store keywords

100 characters, comma separated, no spaces after commas, no words already in the name or subtitle
(Apple indexes those separately, so repeating them wastes the field).

```
logic,brain,deduction,queens,grid,colour,color,daily,offline,relax,teaser,board,solitaire,thinking
```

98 characters. Notes on what is in and what is out:

- `queens` is in because the rules are LinkedIn Queens' rules and that is what people who like this
  genre search for.
- `sudoku` is **out of the keyword field** because it is already in the subtitle. Do not pay for it
  twice.
- No competitor app names. Apple rejects those, and it is a bad look besides.
- `colour` and `color` are both in; Apple does not stem across spellings.

Play has no keyword field. Play indexes the title, short description and long description, so the
description should explain the game in ordinary language, without repeating every search term.


## 3. Description

The canonical [description](../../store/en-US/description.txt) has five sentences,
78 words and 397 characters, within both stores' 4,000-character limit.
Both listings use US English.

> Sodogku is a logic puzzle with dogs instead of numbers. Place one dog in each row, column and colored region, with no two touching, even at the corners.
>
> Tap once to cross off a square and twice to place a dog, on boards that grow from 4x4 to 10x10. There's a new puzzle every day, and you don't need an account to play.
>
> Play free with ads, or buy Sodogku Pro once to remove ads and play offline.

The previous live description had 151 words. It repeated the lack of signup,
ended with a slogan and spent several sentences explaining the same rules. The replacement
keeps the rules, gestures, board sizes and daily puzzle, and makes the free-with-ads and
one-time Pro choice explicit. Offline play is stated as a Pro benefit.

Player-facing release notes live beside the description. Internal commit messages and
changelog markup do not belong in the stores' What's New field.

## 4. Screenshot plan

Eight captured, in `docs/store/screenshots/android-phone/`. Play takes up to eight; the first three
are what almost everyone sees, because Play shows a scrollable row and most people never scroll.

> **None of these eight can be submitted as they stand.** They were captured against a build that
> has since moved, and two of them are now wrong rather than merely dated. `02-good-dog.png` has a
> **Share** button on the win sheet and the app has no sharing at all any more, which is a
> screenshot advertising a control that is not there. `07-achievements.png` reads "2 of 21 earned"
> over a flat grid, and the screen has 74 badges on nine labelled shelves (checked December 20, 2026). Recapture the set
> before anything is filed. The plan below is still the right plan; it is the frames that are
> stale.

Order matters more than count. This order answers, in sequence: what is this, why would I care, is
there enough of it.

| # | File | Screen | What it has to prove |
|---|---|---|---|
| 1 | `01-place-the-dogs.png` | 7x7 mid-attempt, three dogs down, auto-mark cascade visible, one red X | The mechanic in one glance. You can see that placing a dog cleared its row, column and colour, which is the thing that makes the game feel good and is impossible to explain in a sentence. |
| 2 | `02-good-dog.png` | Win sheet: dog, "Good dog!", paw rating, score, streak. **Recapture: the current file shows a Share button, and three paw slots where the rating now runs to five** | The reward. Also the only place the paw rating appears, so it doubles as "there is a score here and you can do better". |
| 3 | `03-ten-by-ten.png` | Level 391, 10x10, eight dogs placed, score 15,268 | Depth. Screenshots 1 and 2 are a small friendly board; this says the game does not run out. |
| 4 | `04-levels-and-daily.png` | Level pane over the board: daily card, level ladder with sizes and Treat rewards | Volume and the daily loop, in the same frame. Locked rows running past 400 do the "this list keeps going" job without a number, which is now the only place the listing makes that point at all. The Treat chips in the current file sit on levels the shipped schedule no longer pays, so this one needs recapturing too. |
| 5 | `05-daily-board.png` | A fresh 7x7 daily, untouched | The palette, clean. This is the prettiest frame in the set and the one that sells the look. |
| 6 | `06-shapes-on-colors.png` | 10x10 with the colourblind glyph set on | Shows the optional shape markers used alongside the colors. |
| 7 | `07-achievements.png` | The badge shelves, a few earned. **Recapture: the current file predates the shelves and says 21** | Something to come back for. Weakest of the eight; drop it first if a stronger frame appears. |
| 8 | `08-treats.png` | Treat explainer dialog with the dog | Shows the helper economy honestly, including that an ad is one way to get more. Optional. |

### Capture recipe

The emulator is 1080x2424, which is 2.24:1. Play rejects screenshots whose long side is more than
twice the short side, so the raws are cropped to 1080x2160 (exactly 2:1, inside the rule) with:

```
sips -c 2160 1080 --cropOffset 150 0 raw.png --out out.png
```

150 rows off the top removes the status bar and lands just above the header buttons; the remaining
114 off the bottom removes the gesture bar and stops short of the booster pills. Re-check both edges
if the layout moves.

Frames were driven with `scripts/dev/drive.py` (`text`, `tap`, `shot`) against a debug build on
`emulator-5554`.

### What is missing

- **No onboarding or tutorial frame.** Capturing one needs `drive.py launch --fresh`, which wipes
  app data, and another agent was mid-session on the same emulator. Worth adding: a coach-mark
  frame is a good #2 or #3 for a puzzle game because it says "this teaches you".
- **iOS product-page screenshots are uploaded**, four of them, from the designed export frames
  resized to 1284x2778 for the 6.5" slot. The claim that lived here, that iOS had never been run on
  this machine, stopped being true well before that: Xcode builds and the simulator both work.

- **The `sodogku_pro` review screenshot is a real capture, not an export frame**, and lives at
  `docs/store/screenshots/ios-review/sodogku-pro-iap.png`. 1206x2622 from an iPhone 17 Pro
  simulator, taken of the actual paywall reached through Settings, "Get Sodogku Pro". It is the
  copy of what Apple holds; re-upload it rather than re-shooting if the console ever loses it.
  Two things about the capture that are not obvious:
  - **The price renders.** `$4.99` comes back from StoreKit on the simulator even with no
    `Products.storekit` configuration, which is not what `StoreBilling.swift`'s setup comment
    predicts. Do not assume a blank price and mock one up.
  - **The status bar was staged**, `simctl status_bar ... override --time 9:41`, and the app was
    relaunched from the home screen first, because launching it over another app leaves a
    "◀ Doublestack" return chip in the corner that no override removes. Clear the override
    afterwards.

### The `sodogku_pro` review notes, as filed

Kept here because the console is the only other copy, and because the paragraph about where the
purchase lives goes stale the moment an entry point moves. Re-check it against
`features.md#pro` before a resubmission.

> Sodogku Pro is the app's only in-app purchase. It is a one-time non-consumable, not a
> subscription, and nothing renews.
>
> How to reach the purchase screen shown in the attached screenshot: from the board, tap the gear
> in the top right to open Settings, scroll to the "Sodogku Pro" section, and tap "Get Sodogku
> Pro". The same screen also opens from the Go Pro button in the level drawer, and from the
> level-complete and level-failed screens.
>
> What Pro unlocks: no ads, unlimited offline play, continues, skips and streak freezes without
> watching an ad, boosters topped back up at the start of every attempt, and every level in the
> campaign open from the start.
>
> Restoring a purchase: Settings has a "Restore purchases" row directly under "Get Sodogku Pro".
> It is always present, whether or not the player already owns Pro, and it calls
> `AppStore.sync()`.
>
> The app has no accounts and no sign-in. The entitlement belongs to the Apple Account that bought
> it, so no demo credentials are needed to test any of the above.

**If you are filling these fields with a browser agent:** App Store Connect's text fields are
React-controlled. Setting `value` on the element makes the page look right and even enables Save,
but the next render throws the text away and Save silently does nothing. Type real keystrokes.
Uploads are the opposite: a file input persists as soon as it is set, with no Save at all.
- **No feature graphic** (Play, 1024x500) and no App Store preview video. Both want the icon
  artwork first.


## 5. Categorisation and the rest of the form

| Field | Play | App Store |
|---|---|---|
| Category | Games / Puzzle | Games / Puzzle (secondary: Board) |
| Contains ads | Yes | N/A (declared via the label) |
| In-app purchases | Yes, one managed product `sodogku_pro`, $4.99 | Yes, one non-consumable, same id and price |
| App price | Free, all 175 regions | Free, all 175 regions |
| Content rating | Everyone, IARC filed 2026-09-21, sole descriptor "In-Game Purchases" | 4+, calculated 2026-09-21, no override |
| Target audience | 13+ on the general-audience branch (`features.md#audience-and-consent`) | N/A |
| Privacy policy URL | `https://nightjarlabs.llc/sodogku/privacy` | same |
| Support URL | `https://nightjarlabs.llc/contact` | same |

Data safety and the privacy nutrition label are in
[`data-safety.md`](./data-safety.md), not here.

### The two age-rating answers that are judgement, not fact

Both are on Apple's form and both would be easy to answer differently on a
re-file, so they are recorded rather than re-derived. Everything else on that
questionnaire is None or No.

- **Contests: Infrequent.** Apple's 2025 wording is "events that allow users to
  compete with one another for rankings, rewards, or the achievement of personal
  goals", which the Game Center boards plainly are. Infrequent rather than
  Frequent because the boards are a screen you go to from Settings, not part of
  the loop. It does not move the rating off 4+, but it is why Apple lists
  **Afghanistan and Morocco** as places the app will not be sold under local law.
  Answering None would be tidier and would not be true.
- **Social Media Disabled for Users Under 13: No.** The row stays enabled even
  with Social Media answered No, and Next will not advance until it is answered.
  Yes would assert that we call the Declared Age Range API before enabling social
  features. We have no social features and call no such API, so No is the answer
  that is true. It has no effect on the rating.


## 6. Copy that has to match the app

Re-check the release files when these behaviours change:

- The rule chips require one dog per row, column and colored region, with no touching.
- One tap marks a square and two taps place a dog.
- Board sizes run from 4x4 to 10x10, matching `Board.MIN_SIZE` and `Board.MAX_SIZE`.
- The daily board changes each day and does not require an account.
- Free play includes ads. Pro is a one-time purchase that removes ads and the offline block.

The [game reference](../reference/features.md) describes these rules and the ad and offline
conditions. Keep the description free of a campaign level count or a hardcoded Pro price.
