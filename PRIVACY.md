# Privacy policy — Reader's Dharma

*Last updated: 19 December 2026*

Reader's Dharma (`com.freedomfighter.readersdharma`) is an independent open-source application published by Pierre Gallaz. It lets you search, listen to, download, transcribe on your phone and read page by page the Buddhist teachings hosted on [Dharma Seed](https://dharmaseed.org). It is free, has no ads, no account and no tracking.

## Data the app collects

None. The app does not collect, store or transmit any personal data to its publisher or to anyone else, and it contains no analytics, advertising or crash-reporting library.

## Catalogue, audio streaming and offline downloads

The app ships with an offline search index of the public Dharma Seed catalogue. When online, it may perform a lightweight incremental check against `dharmaseed.org/api/1/` once a day (unless you turn off *automatic catalogue refresh* or enable *offline-only mode* in *Settings*), and fetches audio recordings or public teacher portraits from `dharmaseed.org` only when you play, view or download them.

All talks remain the work of their teachers and of Dharma Seed (`CC BY-NC-ND 4.0`). Optional *dāna* (donation) links simply open a public donation web page in your browser: Dharma Seed's, or, in the GitHub and F-Droid version, also the teacher's own. The Google Play version links to Dharma Seed's donation page only. No payment is processed inside the app.

## On-device transcription, reading, summary and translation

Speech transcription (via `whisper.cpp`), voice-change paragraph segmentation, optional main-point summaries and optional local translation (via `llama.cpp`) all run locally on your phone. No audio and no transcript ever leaves your phone for transcription, summarisation or translation.

When you use transcription, summarisation or translation for the first time, the app downloads the required open-weights speech or language model directly from `huggingface.co` (with automatic fallback mirrors on `github.com/funkypitt/readers-speech` and `gallaz.ch/models`, or local `.bin` / `.gguf` file import). These are plain HTTPS file requests carrying no personal identifier, and you can delete any downloaded model at any time from *Settings*. To avoid duplicate downloads, sibling Reader's apps installed on the same phone and signed by the same publisher may read those model files read-only.

## Personal notes, favourites, collections and optional WebDAV export

Your listening positions, favourites, collections, personal notes, downloaded MP3s and transcripts stay in the app's private storage on your phone and are deleted when the app is uninstalled.

If you configure an optional WebDAV library folder (for example your own Infomaniak kDrive or Nextcloud for *Reader's Books*), completed transcripts are exported as EPUB books to that folder and nowhere else. When you explicitly export MP3s to a local folder, share a collection or save a backup file, it is written only where you choose.

## Permissions

- **Internet & network state (`INTERNET`, `ACCESS_NETWORK_STATE`)**: to stream or download talks from `dharmaseed.org`, download optional offline speech/language models from `huggingface.co`, and export EPUB transcripts to your own optional WebDAV server.
- **Foreground services (`MEDIA_PLAYBACK`, `DATA_SYNC`) & wake lock**: so audio playback, offline downloads and on-device transcription continue reliably when the screen turns off, always with a visible notification.
- **Notifications (`POST_NOTIFICATIONS`)**: to display playback, download and transcription controls.

## Children

The app is not directed at children and collects no data from anyone.

## Contact

Pierre Gallaz — pierregallaz@gmail.com

Source code: https://github.com/funkypitt/readers-dharma
