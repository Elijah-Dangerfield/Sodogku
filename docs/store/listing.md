# Store listing

Release copy lives in [description.txt](../../store/en-US/description.txt),
[short_description.txt](../../store/en-US/short_description.txt) and
[release_notes.txt](../../store/en-US/release_notes.txt). The description is shared by
Google Play and the App Store. The short description is for Play.

Checked on December 21, 2026: iOS 0.4.4 is live with this description, and no App Store review is
pending. The new subtitle, promotional text, keywords, screenshots, previews and header/search videos
below are in the 0.4.5 draft, which has not been submitted.

## 1. Names and short copy

| Field | Value | Limit |
|---|---|---|
| Play title | `Sodogku: Dog Logic Puzzle` | 30 |
| App Store name | `Sodogku` | 30 |
| App Store subtitle | `Daily dog logic puzzles` (live: `Sudoku rules, zero numbers`) | 30 |
| Play short description | `A logic puzzle with no numbers. Work out where every dog belongs.` | 80 |
| App Store promotional text | `Solve a new dog puzzle every day, then work through a campaign that grows from 4x4 boards to 10x10.` (live: `A new board every day, the same one for everybody.`) | 170 |

The old subtitle promised Sudoku rules, and colored regions with no touching are not Sudoku's
rules. The release files do not set the app name, subtitle or keyword field.

## 2. App Store keywords

100 characters, comma separated, no spaces after commas, no words already in the name or subtitle
(Apple indexes those separately, so repeating them wastes the field).

```
sudoku,star battle,queens,grid,brain teaser,puppy,region,board,deduction,casual,solve,thinking,place
```

100 characters. The set still live is
`logic,brain,deduction,queens,grid,colour,color,daily,offline,relax,teaser,board,solitaire,thinking`.

- `logic` and `daily` moved into the subtitle, so they left this field.
- `sudoku` came in because the new subtitle no longer carries it.
- `queens` and `star battle` are generic names for this kind of puzzle. No competitor app names.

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

## App Store assets, December 21, 2026

The replacement set lives in [app-store](app-store). It is uploaded to the unsubmitted 0.4.5 draft.

| Asset | Files | Notes |
|---|---|---|
| Screenshots | [iPhone 1320x2868](app-store/screenshots/iphone-1320x2868), [1206x2622](app-store/screenshots/iphone-1206x2622), [1284x2778](app-store/screenshots/iphone-1284x2778), [iPad 2064x2752](app-store/screenshots/ipad-2064x2752) | Six each, in file order. The iPad set shows the iPad app. |
| Header and search videos | [motion](app-store/motion) | 3840x1646 for 10 seconds and 3840x2560 for 12 seconds, looping and silent. iOS 27 and later. The MP4s stay out of git, and [the HTML sources](../../art/source/google-play/motion) rebuild them. The stills are in [creative](app-store/creative). |
| Preview posters | [posters](app-store/posters) | Frame 00:03:14 of each preview. |
| Previews | In the delivery ZIP | iPhone 886x1920 and iPad 1200x1600, 24 seconds. 33 MB each, so they stay out of git. |

Rebuild steps are in [art/source/app-store](../../art/source/app-store/README.md).

Prepared for the captures: saved progress (level 57, level 420, a six-day streak, 17 earlier badges), the
December 16 daily board, and the optional "Cross off squares for me" setting, which is off by
default. Every placement, score, badge and win on screen came from the app. The save counts as a
new install, so ads and the Pro price line do not appear.

## Visual audit, December 20, 2026

This is the audit that led to the set above. Its live and pending status is out of date.

Read [Apple's asset guidance](https://developer.apple.com/app-store/asset-best-practices/) and checked the public US listing, App Store Connect API and the authenticated version page. This is an assessment; assets and metadata were not changed in App Store Connect.

### What is actually published or submitted

Live iOS 0.4.2 and submitted 0.4.4 use identical image files. Each has **four iPhone screenshots and four iPad screenshots**, rather than eight screenshots in one carousel. Both have no app previews. The submitted version's header/search wells are empty, and Asset Library shows zero assets. The legacy screenshots still exist in their version placements.

| iPhone order | Existing caption | Assessment |
|---|---|---|
| 1 | Find the dogs | The only board image. Keep gameplay first, with a larger board and fewer small details competing for attention. |
| 2 | Keep your streak | Explains returning before showing enough of the puzzle itself. Move this later or show the daily puzzle instead. |
| 3 | Give it your best | The dog and paw rating show the reward, but another full non-board screen uses space that could show puzzle variety. |
| 4 | Play with no ads | The Pro body has visibly broken line wrapping. Replace this asset; the description already explains the paid option. |

The first iPad asset is the win poster, with an iPhone frame inside a larger yellow canvas. Replace the tablet set with actual iPad UI and lead with a board. Retain the existing dog icon; I would spend the next production effort on the screenshots.

### Recommended production order

1. **Recapture six screenshots from the shipping UI:** a partly solved board, one tutorial interaction, the daily puzzle, a larger 10x10 board, a win with the dog and paw rating, and the trophy shelves. This makes the first three explain playing, learning and returning. Give each frame one short caption and check it at search-result size.
2. **Prepare static header/search artwork.** Use the existing dog artwork, board cells and app colors, with the dog and puzzle together inside Apple's marked art safe area. The yellow dog-head introduction is useful visual material here. Preview both placements and orientations before submission. Apple's [creative specifications](https://developer.apple.com/help/app-store-connect/reference/app-information/creative-assets-specifications) allow a universal PNG for both placements, at 5244x2950 with a 1402x962 art safe area at x1921, y660. These placements are for iOS/iPadOS 27 and later.
3. **Record one fresh, roughly 20-second app preview.** Show a readable move, the automatic cross-outs and a solve, then a brief daily/trophy glimpse. Use a board as the poster frame. Keep the demonstration understandable when muted; music is optional. Apple's [preview specification](https://developer.apple.com/help/app-store-connect/reference/app-information/app-preview-specifications) requires 15 to 30 seconds. Prepare tablet captures alongside the phone work.

Keep the submitted 78-word description. For the next editable metadata update, replace **“Sudoku rules, zero numbers”** with **“Daily dog logic puzzles”**. Sodogku's colored-region and no-touch rules differ from Sudoku, so the current subtitle creates the wrong expectation. Review the keyword field alongside any subtitle change.

I would defer In-App Events until there is a real limited-time event, and product-page experiments until there is enough traffic to learn from them. The immediate deliverables are a screenshot set and static creative, followed by the video.

### App preview source requirement

Apple's [guideline 2.3.4](https://developer.apple.com/app-store/review/guidelines/#accurate-metadata) requires app previews to use screen captures of the app itself. Claude can edit supplied footage and add explanatory overlays; a generated imitation is not an App Store preview capture. Original header/search artwork is separately permitted by 2.3.14. Device-specific previews should use the corresponding app experience. The reference packet includes actual iPhone recordings; native iPad footage is not included.

### Submission timing

Leave the 0.4.4 bug-fix review in place. Apple permits [standalone creative-asset review and publishing approved header/search assets to a live version](https://developer.apple.com/help/app-store-connect/manage-app-information/manage-your-app-store-assets), without another app version. Screenshot and app-preview replacements still require an editable version. Prepare those for the next suitable metadata submission.

## 4. Google Play assets

The current set is in [google-play](google-play): a 1024x500 feature graphic, six 1080x1920 phone
screenshots and six 2560x1440 tablet screenshots. The tablet files fill both the 7-inch and 10-inch
slots. Keep file order. The layered sources are in
[art/source/google-play](../../art/source/google-play).

Play Console scrambles files uploaded together. Upload them to the asset library, then select them
in order and choose "Attach to listing".

The older raw captures in `screenshots/android-phone` are out of date and should not be uploaded.

### What is missing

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
- **Play promo video.** https://www.youtube.com/watch?v=adYofuq6GlI, unlisted on the Nightjar Labs channel. Keep it unlisted or public, with ads off. The thumbnail is in [google-play/video](google-play/video); the MP4 stays out of git.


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
