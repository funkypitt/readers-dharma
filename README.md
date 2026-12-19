![Reader's Dharma](docs/banner.png)

# Reader's Dharma

Search, listen offline, **transcribe on your phone** and **read page by page like a book** the 49,400+ Buddhist talks and guided meditations freely offered on [Dharma Seed](https://dharmaseed.org). Independent open-source app in the [Reader's](https://funkypitt.github.io/gallaz-ch-eink/#readers) series — six interface languages, warm parchment & cocoa theme by default (plus *Bodhi* and classic *Reader's* e-ink palettes), no account, no tracking.

## Key points

* **Turn spoken teachings into readable pages**: one tap transcribes any talk locally on the phone ([whisper.cpp](https://github.com/ggerganov/whisper.cpp), nothing uploaded), segments paragraphs on pauses, and opens it in a whole-line paginated book reader (tap left/right to turn pages, or follow highlighted passages while listening). Optional local key-point summary and translation; export as `.epub` (including automatic WebDAV delivery to *Reader's Books*) or `.txt`.
* **Instant offline search across the full archive**: ships with a pre-indexed SQLite + FTS4 database of 49,400+ talks, 1,240+ teachers, 4,400+ retreats and 380+ centres, refreshed silently once a day by lightweight incremental sync (`dharmaseed.org/api/1/`).
* **30 multilingual Dhamma themes & language filtering**: 15 Pāli Canon subjects (*Four Noble Truths, Satipaṭṭhāna, Ānāpānasati, Brahmavihāras, Jhānas, Vipassanā, Khandhas, Paṭiccasamuppāda, Suññatā, Nibbāna…*) and 15 subjects emerging from the talks (*Guided meditations, Q&A, Open awareness, Embodiment, Papañca, Grief, Daily life…*), filterable everywhere by spoken language (English, Français, Deutsch, Italiano, Español, Schwyzerdütsch, Pāli…).
* **Offline listening & uninterrupted retreat playback**: 1-tap `↓` download on any talk, batch download for whole retreats or collections, dedicated *Offline* tab, notifications never cut speech, plus an optional *uninterrupted playback (retreat)* mode.
* ** Collections, favourites & Retreat Player export**: star talks, write searchable personal notes, share or import collections and favourites with other users via link or `.json` file, and export an entire collection or retreat as numbered `.mp3` files (`01 - Teacher — Title.mp3`) into a local folder for *Retreat Player* or *Retreat Timer*.
* **Respect for *dāna* and Creative Commons**: all recordings remain the work of the teachers and of Dharma Seed (`CC BY-NC-ND 4.0`). Prominent *dāna* links open Dharma Seed's and each teacher's own donation page directly in your browser. The Google Play build (`-PplayStore`) links to Dharma Seed only.
* Permissions: internet (streaming, audio/model downloads, optional WebDAV EPUB export), foreground services (`mediaPlayback`, `dataSync`), wake lock and notifications. [Privacy policy](PRIVACY.md) ([FR](PRIVACY.fr.md)).

## Install

- **Google Play** and **F-Droid**: see [gallaz.ch/apps](https://funkypitt.github.io/gallaz-ch-eink/#readers-dharma).
- **APK**: attached to the [latest release](../../releases/latest).

## Build

```bash
git clone --recursive https://github.com/funkypitt/readers-dharma.git
export JAVA_HOME=/path/to/jdk-21
./gradlew assembleDebug
```

minSdk 29, targetSdk 36. `speech/` is the [readers-speech](https://github.com/funkypitt/readers-speech) submodule (`whisper.cpp` + `llama.cpp` JNI). To rebuild the pre-seeded offline catalogue from Dharma Seed's public API before building: `python3 tools/fetch_dharmaseed_db.py`.

## Crédits / Credits

Les enseignements audio appartiennent à leurs enseignants et sont hébergés par [Dharma Seed](https://dharmaseed.org) (`CC BY-NC-ND 4.0`). *Reader's Dharma* est un projet indépendant non affilié à Dharma Seed.

© 2026 Pierre Gallaz. Développé avec [Claude Code](https://claude.com/claude-code) (Anthropic). Licence MIT, voir `LICENSE`.
