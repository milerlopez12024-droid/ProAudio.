# Pro Audio Rack (Android Native — Kotlin + Jetpack Compose)

Proyecto nativo completo para Android Studio con procesamiento DSP continuo de **32-bit Float a 48 kHz**, reproductor local **Media3 ExoPlayer (solo lectura)** y captura global de audio con **Shizuku** (+ respaldo automático `AudioPlaybackCaptureConfiguration`).

## Módulos incluidos
1. **Motor DSP (`RackDspEngine.kt`)**:
   - Filtros Biquad de precisión, cruce Linkwitz-Riley LR24, filtro subsónico PFM.
   - Sintetizador subarmónico tipo Epicenter (Wide, Sweep, Effect + restaurador armónico).
   - BBE Sonic Maximizer, curva Loudness, dinámica multibanda Breakaway 5 bandas y limitador look-ahead.
   - Ecualizador gráfico dual de 31 bandas 1/3 octava ISO.
2. **Reproductor Local Solo Lectura (`LocalMusicPlayer.kt`)**:
   - Escanea archivos MP3/FLAC/WAV/AAC mediante `MediaStore` y extrae carátulas/metadatos con `MediaMetadataRetriever` estrictamente en memoria sin modificar archivos originales.
3. **Captura Global Shizuku (`ShizukuAudioCaptureManager.kt` + `AudioCaptureUserService.kt`)**:
   - Usa `dev.rikka.shizuku:api` y `dev.rikka.shizuku:provider` con `IRackAudioService.aidl` para capturar audio del sistema (YouTube y apps externas) sin diálogos repetitivos.
   - Respaldo automático mediante `PlaybackCaptureFallbackService` (`MediaProjection` + `ForegroundService`).

## Compilación
1. Descomprime este archivo ZIP y abre la carpeta en **Android Studio Ladybug / Meerkat** (JDK 17).
2. Sincroniza Gradle y ejecuta en un dispositivo Android 10+ (API 29+).
