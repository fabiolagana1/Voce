package com.example.stt

/**
 * Configurazione del modulo isolato Speech-to-Text per i vocali (es. WhatsApp).
 *
 * Per rimuovere in futuro questa funzionalità senza toccare il lettore Text-to-Speech:
 * 1. Imposta ENABLE_VOICE_STT_MODULE = false (oppure elimina l'intero package `com.example.stt`).
 * 2. Rimuovi gli intent-filter audio e application/ogg da AndroidManifest.xml.
 */
object SttFeatureConfig {
    const val ENABLE_VOICE_STT_MODULE: Boolean = true
}
