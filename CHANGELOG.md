# Changelog

## [2.5.0-beta7]
### Комплексное закрытие уязвимостей безопасности, приватности и багов (Beta 7)
- Добавлена проверка домена TLS-сертификата (endpointIdentificationAlgorithm = HTTPS) и лимит ответа 2 МБ во всех SOCKS5+TLS соединениях
- Заменён чёрный список аргументов ByeDPI на строгий белый список (защита от инъекции флагов и открытия прокси наружу)
- Исправлены fail-open проверка подписи APK, path traversal в Firebase DELETE, SSRF через локальный прокси, фишинг-обход в Google WebView и JS/Cookie-инъекция в WebView-плеере
- Убрана загрузка Bot Token из Firebase, включено fail-closed шифрование Keystore и PBKDF2 310k итераций для ТВ-входа, расширено маскирование cookies и исключения бэкапов
- Исправлены передача хоста в WatchParty, document.hidden и утечки коллбэков в WebView, DateTimeFormatter, ограничение потоков прокси, гонки YouTubeAuthManager и очистка слота ТВ-входа
- Убран тихий откат release-сборки на debug-ключ и добавлена очистка Log.w/e в R8
