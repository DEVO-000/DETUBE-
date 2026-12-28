# Changelog

## [2.5.0-beta8]
### Финал аудита безопасности, стабильности и сборки (Beta 8)
- Удалён external-cache-path из file_paths.xml (защита скачанного APK от подмены)
- Добавлено маскирование секретов и потокобезопасность в CrashBugTracker и NetworkClient, исправлены проверки доменов и убран блокирующий Thread.sleep
- Импорт и экспорт JSON-бэкапа настроек перенесены в фоновый поток с лимитом 2 МБ
- Добавлена корректная остановка по onTimeout (Android 15+) в DownloadForegroundService
- В scripts/build_byedpi.sh добавлена проверка коммита, строгая ошибка CI без NDK и поддержка архитектуры x86_64

## [2.5.0-beta7]
### Комплексное закрытие уязвимостей безопасности, приватности и багов (Beta 7)
- Добавлена проверка домена TLS-сертификата (endpointIdentificationAlgorithm = HTTPS) и лимит ответа 2 МБ во всех SOCKS5+TLS соединениях
- Заменён чёрный список аргументов ByeDPI на строгий белый список (защита от инъекции флагов и открытия прокси наружу)
- Исправлены fail-open проверка подписи APK, path traversal в Firebase DELETE, SSRF через локальный прокси, фишинг-обход в Google WebView и JS/Cookie-инъекция в WebView-плеере
- Убрана загрузка Bot Token из Firebase, включено fail-closed шифрование Keystore и PBKDF2 310k итераций для ТВ-входа, расширено маскирование cookies и исключения бэкапов
- Исправлены передача хоста в WatchParty, document.hidden и утечки коллбэков в WebView, DateTimeFormatter, ограничение потоков прокси, гонки YouTubeAuthManager и очистка слота ТВ-входа
- Убран тихий откат release-сборки на debug-ключ и добавлена очистка Log.w/e в R8
