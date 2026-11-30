# Jarvis AI — Multilingual Android Voice Assistant

Jarvis AI is a native Kotlin & Jetpack Compose Android personal voice assistant supporting **English**, **Hindi (हिन्दी)**, and **Marathi (मराठी)**, custom ElevenLabs voice synthesis (`wDsJlOXPqcvIUKdLXjDs`), persistent cloud memory, real-time web intelligence, live device telemetry, and confirmed Android device automation.

## Core Capabilities
- **Multilingual Intelligence (Firebase AI Logic)**: Powered by Gemini (`gemini-3.8-flash` default, switchable to `gemini-3.5-flash-lite` or `gemini-4-argon`) with automatic language detection and mixed-language conversation across English, Hindi, and Marathi.
- **Custom Voice & Speech Engine**:
  - **Speech-to-Text**: Android `SpeechRecognizer` supporting `en-US`, `hi-IN`, `mr-IN`, live RMS audio waveform, continuous conversation mode, and `"Hey Jarvis"` wake-word mode.
  - **Text-to-Speech**: ElevenLabs `eleven_multilingual_v2` API configured with voice ID `wDsJlOXPqcvIUKdLXjDs`, with automatic fallback to Android native multilingual `TextToSpeech` when `ELEVENLABS_API_KEY` is not yet configured.
- **Persistent Personal Memory Vault (Cloud Firestore + Google Sign-In)**:
  - Stores user-approved preferences, project details, notes, and facts under `/users/{uid}/memories` and conversation history under `/users/{uid}/conversations`.
  - Enforces strict zero-trust security rules (`firestore.rules`) and Credential Manager Google Sign-In.
- **Real-Time Information Tools**:
  - Live weather forecasts via Open-Meteo (`api.open-meteo.com`).
  - Live tech & world headlines via Hacker News API.
  - Live multilingual Wikipedia knowledge lookup (`en`, `hi`, `mr`).
  - Clearly distinguishes live retrieved data from model knowledge.
- **Confirmed Android Device Automation & Telemetry**:
  - Discovers and launches installed apps, searches Google, opens YouTube, WhatsApp, Spotify, Chrome, Settings, and dispatches media playback controls—always gated behind explicit user confirmation.
  - Live monitoring of CPU load, RAM usage, app heap, storage, battery, and network state.

## Configuration & Secrets
1. **Firebase AI Logic & Firestore**: Provisioned automatically via Firebase App Check and `google-services.json`.
2. **ElevenLabs Custom Voice (`wDsJlOXPqcvIUKdLXjDs`)**:
   - Open the **Secrets** panel in Google AI Studio.
   - Set `ELEVENLABS_API_KEY` to your ElevenLabs API key.
   - Rebuild the app. When configured, Jarvis automatically speaks English, Hindi, and Marathi using voice ID `wDsJlOXPqcvIUKdLXjDs`.
