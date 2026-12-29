# DETUBE+ — обновления

Публичный канал обновлений приложения **DETUBE+** (`app.tubebox`). Приложение при запуске (не чаще раза в 6 часов) читает [`update.json`](update.json) отсюда (raw.githubusercontent.com) или с зеркала jsDelivr и предлагает скачать новую версию из раздела Releases.

```json
{"versionCode": 54, "versionName": "1.12.0", "apkUrl": "https://github.com/DEVO-000/DETUBE-/releases/download/v1.12.0/DETUBE-v1.12.0.apk", "notes": "...", "sha256": "..."}
```

Как выпустить новую версию:
1. Собрать APK, посчитать `sha256sum`.
2. Создать релиз с тегом `vX.Y.Z` и прикрепить `DETUBE-vX.Y.Z.apk`.
3. Обновить `update.json` (versionCode, versionName, apkUrl, notes, sha256) в ветке `main`.

Бесплатно: GitHub Releases и raw-файлы не тарифицируются. Токен в приложении не хранится — репозиторий должен быть публичным.
