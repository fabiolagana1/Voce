<div align="center">

# Voce

**Minimal dark Android Text-to-Speech reader & on-device WhatsApp voice note transcriber.**

[![Latest Release](https://img.shields.io/github/v/release/fabiolagana1/Voce?style=flat-square&color=blue)](https://github.com/fabiolagana1/Voce/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/fabiolagana1/Voce/total?style=flat-square&color=brightgreen)](https://github.com/fabiolagana1/Voce/releases)
[![License: MIT](https://img.shields.io/github/license/fabiolagana1/Voce?style=flat-square)](LICENSE)
[![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3DDC84?style=flat-square&logo=android&logoColor=white)](https://github.com/fabiolagana1/Voce/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org/)

[Download Latest APK](https://github.com/fabiolagana1/Voce/releases/latest) · [Report Bug](https://github.com/fabiolagana1/Voce/issues/new?template=bug_report.md) · [Request Feature](https://github.com/fabiolagana1/Voce/issues/new?template=feature_request.md) · [Italiano](#-italiano)

</div>

---

## Why Voce?

Voce is a **100% free, open-source, privacy-first** Android app built with Kotlin and Jetpack Compose. No accounts, no ads, no subscriptions, and no cloud servers required.

- **Minimal Dark Reader**: Distraction-free dark UI designed for comfortable long-form listening with vertical swipe navigation across text segments.
- **Background Playback**: Listen to articles, notes, or copied text with the screen off via a dedicated Android foreground playback service.
- **Share from Any App**: Select text or share directly from your browser, notes, or messaging apps straight into Voce.
- **WhatsApp Voice Note Transcription (100% On-Device)**: Forward or share `.opus`, `.ogg`, or `.m4a` voice notes from WhatsApp to transcribe them locally using Android's `MediaExtractor` + `MediaCodec` + `SpeechRecognizer` (`EXTRA_AUDIO_SOURCE` on Android 13+) — **zero cloud APIs, zero data sent to third-party servers**.
- **Open Neural Italian Voices**: Built-in catalog and downloader for open-source **Piper VITS ONNX** neural voices (*Paola* & *Riccardo*, MIT/CC0) hosted on Hugging Face, compatible with open Android TTS engines (e.g., SherpaTTS / Piper).
- **In-App GitHub Auto-Updater**: Check and install new releases directly from GitHub Releases without needing the Play Store.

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

- [ ] Add screenshots & demo GIF to README
- [ ] Submit to **IzzyOnDroid** / **F-Droid**
- [ ] Support additional open Piper VITS languages (EN, ES, FR, DE)
- [ ] Playback speed presets & sleep timer
- [ ] Export/share transcriptions with one tap

Have an idea? [Open a Feature Request](https://github.com/fabiolagana1/Voce/issues/new?template=feature_request.md)!

---

## Contributing

Contributions, bug reports, and feature suggestions are very welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request.

---

## 🇮🇹 Italiano

**Voce** è un lettore Text-to-Speech (TTS) Android **gratuito, open-source, scuro e minimale**, progettato per leggere testi lunghi senza distrazioni e trascrivere i vocali di WhatsApp **senza cloud e senza costi**.

### Funzionalità principali
- **Interfaccia scura e minimale** con navigazione a **swipe verticale** tra i paragrafi.
- **Riproduzione in background** con controllo da notifica.
- **Ricezione testi condivisi** da qualsiasi app (browser, note, chat).
- **Trascrizione vocali WhatsApp in locale**: condividi un vocale (`.opus`, `.ogg`, `.m4a`) con Voce per trascriverlo direttamente sul dispositivo senza API cloud.
- **Voci italiane neurali open-source**: download integrato dei modelli **Piper VITS ONNX** (*Paola* alta qualità e *Riccardo* leggero/veloce).
- **Aggiornamenti diretti da GitHub**: installa facilmente le nuove versioni APK direttamente dall'app o tramite **Obtainium**.

---

## License

Released under the [MIT License](LICENSE).
