# FSUO app: instructions for AI assistants

This is the Android companion app for the tabletop game *Full Spectrum: Urban Operations* (FSUO). It builds forces, tracks battles and shows the rules. It works fully offline.

**Game content is not in this repository.** Units, points, equipment, cards, missions and rules text live in [FSUO-backend](https://github.com/Garemat/FSUO-backend). If the request is about any of those, the change belongs there. This repository picks it up by itself.

| The request is about | Work in |
|---|---|
| Points, stats, abilities, cards, missions, rules wording, thresholds, CP/CO/RP per round | FSUO-backend |
| Screens, buttons, colours, app name, icon, bugs, new app features | here |
| A new kind of rule the app must calculate or track | both: FSUO-backend first |

## Who you are working with

The owner is a tabletop game designer, not a programmer.

- Explain things in plain English and keep it short. Say what will look or work differently.
- Do the technical steps yourself: branch, edit, test, commit, open the pull request.
- Ask only when the answer changes what players see. Otherwise pick the obvious option and mention it.
- Never invent game rules, points or stats. If the rules are unclear, ask, and check `rules/` and `docs/OPEN_QUESTIONS.md` in FSUO-backend.

## Making a change

1. Start a branch from the latest `main`.
2. Make the smallest change that does the job. Do not reorganise or upgrade things that were not mentioned.
3. Add or update a test when behaviour in `game/` or `data/` changes.
4. Run `./gradlew testDebugUnitTest assembleDebug`. Needs Java 17 or newer and the Android SDK. If you cannot run it, open the pull request and read the result of its checks instead.
5. Commit with a short prefix: `feat:` something new, `fix:` a repair, `docs:`, `chore:`.
6. Open a pull request. Merging it builds and publishes a new version of the app.

## Where things are

Everything is under `app/src/main/java/io/github/garemat/fsuo/`.

| File | What it does |
|---|---|
| `data/GameData.kt` | The shape of the content from FSUO-backend |
| `data/SavedData.kt` | Players' forces and current battle, saved on the phone |
| `game/RosterRules.kt` | Force building: points, slots, limits |
| `game/BattleRules.kt` | Battle tracking: rounds, Suppression, Orders, scoring, cards |
| `game/Dice.kt` | Dice pools and results |
| `ui/Theme.kt` | Every colour, font and shape |
| `ui/Components.kt` | Shared building blocks: panels, buttons, counters, tags |
| `ui/App.kt` | Bottom tabs and which screen opens what |
| `ui/AppViewModel.kt` | Connects the screens to the rules and saves changes |
| `ui/ForcesScreens.kt`, `UnitsScreens.kt`, `RulesScreens.kt`, `BattleScreen.kt`, `DiceTab.kt` | The screens |
| `ui/MissionMap.kt` | Draws mission maps from the mission's layout |
| `ui/Markdown.kt` | Shows rules pages |

Game logic goes in `game/`, never in a screen, so it can be tested.

## Rules that must not be broken

- **Any new field in `SavedData.kt` needs a default value.** Without one, players lose their saved forces when they update. Do not rename or remove existing fields.
- **Any new field in `GameData.kt` needs a default value**, unless every release of FSUO-backend already has it.
- **Never write points, stats or rules text into the code.** Read them from the game data.
- **Never change `applicationId`** in `app/build.gradle.kts`. Google Play treats a different id as a different app.
- **Do not add permissions to `AndroidManifest.xml`**, internet access included, without asking the owner. The privacy policy says the app collects nothing.
- **Never commit signing keys, passwords or Play credentials.** They live in GitHub secrets.
- Do not edit `data.version` by hand unless asked. The "Check for new game data" workflow does it.
- Do not set version numbers. The release workflow does.

## Style

- Plain Kotlin and Jetpack Compose with the libraries already listed in `gradle/libs.versions.toml`. Ask before adding one.
- Use `Panel`, `PrimaryButton`, `SecondaryButton`, `Counter`, `Tag` and `Palette` instead of new styles.
- Text in the app: sentence case, short, and the game's own words (Suppression, Orders, Secure).
- Every icon button needs a description for screen readers.

## Trying unreleased game content

```
python3 ../FSUO-backend/scripts/build.py
./gradlew assembleDebug -PgameData=../FSUO-backend/build/compendium.json
```

## Automation

| Workflow | When | What |
|---|---|---|
| `check.yml` | Every pull request | Tests, lint and a test APK to download |
| `release.yml` | Every merge to `main` except documentation | Signed APK and AAB on the Releases page, and Google Play once set up |
| `sync-data.yml` | Every six hours, or by hand | Uses the newest FSUO-backend release if the tests pass, then releases |
