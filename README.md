# NothingTube

Альтернативный Android-клиент YouTube на **Kotlin + Jetpack Compose + Material 3 Expressive** в эстетике **Liquid Glass** (пресеты *Nothing* и *YouTube*) со встроенным обходом замедлений и поддержкой **Android TV**.

## Основные возможности
- **Плеер и Shorts:** нативный `Media3 ExoPlayer` + резервный `WebView`, мгновенный запуск видео (предзагрузка при касании карточки + 20 МБ RAM-кэш старта), плавное переключение качества до **4K/60fps**, нативные Shorts, Ambilight, SponsorBlock, русская озвучка (YouTube Dub + Яндекс VOT), Watch Party и фоновое воспроизведение / PiP.
- **Автопилот сети (ByeDPI + sing-box v1.12.14):**
  - Полностью автоматическое нативное ядро **ByeDPI (`libbyedpi.so`)** с параллельным автоподбором (4 стратегии за раз) раздельно для Wi-Fi и 4G/5G, расширенной базой каскадов под белые SNI, слабую связь/CGNAT и защитой от блока 16 КБ.
  - Встроенное ядро **sing-box (`libsingbox.so` v1.12.14)** с поддержкой `VLESS Reality/TLS`, `AnyTLS`, `TUIC`, `Hysteria2`, `VMess`, `Trojan`, `Shadowsocks`, `TLS record_fragment`, подписок с HWID и выбора узлов (до 250 узлов / `urltest`).
  - Пользовательские `SOCKS5 / HTTP / HTTPS` прокси, гибридный режим и резервный DoH.
- **Офлайн-загрузки:** скачивание видео (`MP4`) и аудио (`M4A`) в фоне с докачкой по чанкам, автоматической склейкой 4K, вырезкой рекламы по SponsorBlock и опцией русской озвучки.
- **Интерфейс и Android TV:** динамический масштаб экрана (DPI `180–600`), 10 иконок приложения, тёмная/светлая тема, отдельная сборка для Android TV с полным управлением пультом D-Pad.

## Варианты сборок (APK)
- **`NothingTube-<tag>.apk` (`mobile`)** — для смартфонов, планшетов и экранов авто.
- **`TV-ONLY-NothingTube-<tag>.apk` (`tv`)** — только для Android TV (на телефонах отображается экран-заглушка).

## Сборка
- **CI (GitHub Actions):** автоматическая сборка `mobile` + `tv` APK и публикация релиза по тегу `v*` с описанием из `CHANGELOG.md` (`.github/workflows/release.yml`).
- **Локально:** `./gradlew assembleMobileDebug` (при сборке без NDK/Go нативные шаги пропускаются автоматически).

## Лицензия
Распространяется под лицензией **GNU GPL v3.0** (см. `LICENSE` и `THIRD_PARTY_NOTICES.md`).
