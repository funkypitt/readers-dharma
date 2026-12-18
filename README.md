# Reader's Dharma

Minimalist, fast, offline-first Android player, explorer, transcriber and paginated reader for the [Dharma Seed](https://dharmaseed.org/) archive, built in the *Reader's* series design language.

## Highlights

- **Instant offline archive**: all 49,400+ Dharma Seed talks, 1,240+ teachers, 4,400+ retreats and 388 centers indexed locally with SQLite + FTS4 (`unicode61` diacritic-insensitive + Pāli & multilingual concept expansion).
- **Zero automatic background traffic on launch**: manual differential catalogue updates (`/api/1/` delta sync).
- **Discover by Dhamma themes & keywords**: 16 curated Dhamma & Sutta themes, pinned personal keywords, language filter (including French, German, Swiss German, Spanish, Italian, English and bilingual translated retreats), format filter (talks, guided meditations, Q&A, chanting), and random talk discovery.
- **Organise & annotate**: favourites (★), custom collections/folders, followed teachers (★), and searchable personal notes per talk, all exportable to `readers-dharma-backup.json`.
- **100% on-device speech & reading (`readers-speech`)**:
  - Automatic multi-passage spoken-language detection + Whisper transcription with C99 voice/pause paragraph segmentation (models shared across *Reader's* apps without re-downloading).
  - Audio-synchronised follow-along reading (`TextScreen`) **and** integrated whole-line `StaticLayout` paginated book reader (`PagedReadScreen`), plus local Qwen 2.5 3B main points and Gemma 3 4B translation.
  - Export to `.epub` (local file + *Reader's Books* WebDAV `transcriptions/` shelf) and `.txt`.
- **Dāna**: direct support links for individual teachers and for Dharma Seed (501(c)(3) non-profit).

## Licences

- Application source code: **MIT License**.
- Dharma Seed audio recordings and talk metadata remain the work of their respective teachers, offered through Dharma Seed under **Creative Commons Attribution-NonCommercial-NoDerivatives 4.0 International (`CC BY-NC-ND 4.0`)**. *Reader's Dharma* is an independent application and is not affiliated with Dharma Seed.
