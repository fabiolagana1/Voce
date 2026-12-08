<div align="center">

# Voce

**Fast, modern, no-nonsense dark Android Text-to-Speech reader & on-device WhatsApp voice note transcriber.**

[![Latest Release](https://img.shields.io/github/v/release/fabiolagana1/Voce?style=flat-square&color=blue)](https://github.com/fabiolagana1/Voce/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/fabiolagana1/Voce/total?style=flat-square&color=brightgreen)](https://github.com/fabiolagana1/Voce/releases)
[![License: MIT](https://img.shields.io/github/license/fabiolagana1/Voce?style=flat-square)](LICENSE)
[![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3DDC84?style=flat-square&logo=android&logoColor=white)](https://github.com/fabiolagana1/Voce/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org/)

[Download Latest APK](https://github.com/fabiolagana1/Voce/releases/latest) · [Report Bug](https://github.com/fabiolagana1/Voce/issues/new?template=bug_report.md) · [Request Feature](https://github.com/fabiolagana1/Voce/issues/new?template=feature_request.md) · [Italiano](#-italiano)

</div>

---

## Screenshots

<p align="center">
  <img src="docs/screenshots/reader_dark.jpg" width="280" alt="Voce Dark TTS Reader" />
  &nbsp;&nbsp;&nbsp;&nbsp;
  <img src="docs/screenshots/whatsapp_stt.jpg" width="280" alt="Voce On-Device Voice Note Transcriber" />
</p>

---

## Why I Built Voce

Most open-source Android Text-to-Speech apps online are either **outdated, abandoned, cluttered, or locked behind subscriptions and cloud APIs**. There are very few modern alternatives if you just want something that works immediately.

**Voce** was built to be **fast, modern, practical, and completely no-nonsense**:
- Open it, paste or share any text, and listen immediately in a clean dark UI.
- Receive a long WhatsApp voice note you can't listen to? Share it to Voce and read the transcript in seconds — **100% on-device, zero cloud servers, zero cost**.

---

## Key Features

- **Minimal Dark Reader**: Distraction-free Material 3 dark UI with vertical swipe navigation across paragraphs and crisp typography (`Lora` & `Plus Jakarta Sans`).
- **Background Playback**: Keep listening with the screen off via a dedicated Android foreground playback service and notification controls.
- **Share from Any App**: Share text directly from your browser, notes, or messaging apps straight into Voce.
- **On-Device WhatsApp Voice Note Transcription**: Forward or share `.opus`, `.ogg`, or `.m4a` voice notes to transcribe them locally using Android's `MediaExtractor` + `MediaCodec` + `SpeechRecognizer` (`EXTRA_AUDIO_SOURCE` on Android 13+) — **no cloud APIs, no data leaves your device**.
- **Open Neural Voices (IT & EN)**: Built-in catalog and downloader for open-source **Piper VITS ONNX** neural voices — Italian (*Paola*, *Riccardo*) and US English (*Amy*, *Lessac*, MIT/CC0) hosted on Hugging Face, compatible with open Android TTS engines (e.g., SherpaTTS / Piper).
- **In-App GitHub Auto-Updater**: Check and install new APK releases directly from GitHub without needing the Play Store.

---

## Download & Install

### Option 1 — Direct APK (GitHub Releases)
1. Go to [**Releases**](https://github.com/fabiolagana1/Voce/releases/latest).
2. Download the latest `.apk` file.
3. Open it on your Android device (Android 7.0 / API 24 or higher) and allow installation from unknown sources if prompted.

### Option 2 — Obtainium (Recommended for Auto-Updates)
If you use [**Obtainium**](https://github.com/ImranR98/Obtainium) to track open-source apps directly from GitHub:
1. Open Obtainium and tap **Add App**.
2. Paste `https://github.com/fabiolagana1/Voce`.
3. Tap **Add** — Obtainium will automatically track and update Voce from GitHub Releases.

---

## Build from Source

```bash
git clone https://github.com/fabiolagana1/Voce.git
cd Voce
./gradlew assembleDebug
```

Requirements:
- JDK 17
- Android SDK (compileSdk 36, minSdk 24)

---

## Roadmap

- [ ] Submit to **IzzyOnDroid** / **F-Droid**
- [ ] Support additional open Piper VITS languages (EN, ES, FR, DE)
- [ ] Playback speed presets & sleep timer
- [ ] One-tap export/share for transcriptions

Have an idea? [Open a Feature Request](https://github.com/fabiolagana1/Voce/issues/new?template=feature_request.md)!

---

## Contributing

Contributions, bug reports, and feature suggestions are very welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request.

---

## 🇮🇹 Italiano

### Perché nasce Voce
Online ci sono pochissime alternative open-source per il Text-to-Speech su Android: quasi solo **progetti vecchi, abbandonati o pieni di fronzoli**. **Voce** nasce per essere esattamente l'opposto: **veloce, moderno, pratico e senza fronzoli**, 100% gratuito e senza dipendenze cloud.

### Funzionalità principali
- **Interfaccia scura e minimale** con navigazione a **swipe verticale** tra i paragrafi.
- **Riproduzione in background** con controlli da notifica.
- **Ricezione testi condivisi** da qualsiasi app (browser, note, chat).
- **Trascrizione vocali WhatsApp in locale**: condividi un vocale (`.opus`, `.ogg`, `.m4a`) con Voce per trascriverlo direttamente sul dispositivo senza API cloud.
- **Voci italiane neurali open-source**: download integrato dei modelli **Piper VITS ONNX** (*Paola* alta qualità e *Riccardo* leggero/veloce).
- **Aggiornamenti diretti da GitHub**: installa facilmente le nuove versioni APK direttamente dall'app o tramite **Obtainium**.

---

## License & Legal

- Released under the [MIT License](LICENSE).
- Third-party libraries, fonts (SIL OFL 1.1), and voice model attributions are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
- **Trademarks**: *WhatsApp* is a registered trademark of Meta Platforms, Inc. *Android* is a trademark of Google LLC. Voce is an independent open-source project and is not affiliated with, endorsed by, or sponsored by Meta Platforms, Inc. or Google LLC.
