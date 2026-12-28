# FSUO Companion

Android companion app for **Full Spectrum: Urban Operations**, a tabletop skirmish game set in 2038.

- **Forces:** build a force within the points limit, equip it, share it.
- **Units:** all nine factions, with stats, abilities and background.
- **Rules:** a searchable rules reference, equipment, objective and event cards, and missions with maps.
- **Battle:** track Suppression, models, ammo, Orders, objectives, cards and score. Includes a dice roller.

It works offline, needs no permissions and collects no data.

## Get the app

Download the `.apk` from the [latest release](https://github.com/Garemat/FSUO/releases/latest) and open it on an Android phone (Android 7 or newer).

## Change something

| To change | Go to |
|---|---|
| Points, stats, cards, missions or rules | [FSUO-backend](https://github.com/Garemat/FSUO-backend), and read its [how-to guide](https://github.com/Garemat/FSUO-backend/blob/main/docs/HOW_TO_UPDATE.md) |
| How the app looks or works | This repository, with an AI assistant. [AGENTS.md](AGENTS.md) tells it what it needs to know |

You can ask in plain words, for example: "Make the Suppression blocks bigger", or "Add a button to the battle screen that rolls for initiative". The assistant opens a pull request. When its check turns green you can download a test version from it, then merge to publish.

## Build it yourself

Needs Java 17+ and the Android SDK (Android Studio includes both).

```
./gradlew assembleDebug
```

The game content is downloaded during the build. `data.version` says which release of FSUO-backend is used.

## Publishing

See [docs/PUBLISHING.md](docs/PUBLISHING.md) for releases, signing and Google Play.

## Rights

Full Spectrum: Urban Operations, its rules, setting and unit profiles belong to their author.
