# TelegramTV — сборка, релизы и безопасность

## 1. Репозиторий и workflow

- Repository: https://github.com/Lucis-Caelum/TelegramTV
- Main branch: `main`
- Workflow: https://github.com/Lucis-Caelum/TelegramTV/actions/workflows/build-apk.yml
- Releases: https://github.com/Lucis-Caelum/TelegramTV/releases

В истории проекта GitHub Actions собирал Android APK и публиковал прямой APK asset в GitHub Release. ZIP Artifact workflow — вспомогательный артефакт; пользователю телевизора нужна прямая ссылка на `.apk`.

## 2. Telegram API secrets

Используемые имена GitHub Actions Secrets:
- `TELEGRAM_API_ID`
- `TELEGRAM_API_HASH`

Значения секретов не копировать в этот документ, README, коммиты, issue, логи или открытые файлы. API Hash считать секретом. Если секрет случайно попал в публичный Git, удалить его из текущего кода недостаточно — нужно отозвать/перегенерировать его в соответствующем сервисе.

Официальная точка управления Telegram API: https://my.telegram.org/apps

## 3. Подпись APK

В ранней истории 0.1.0 использовался `app-debug.apk`, подписанный debug-ключом. Для более поздней 0.3.0 в ходе работы сообщалось о постоянной подписи и возможности обновлять приложение поверх предыдущей версии.

Не делать вывод о release signing только по имени файла или зелёному CI. Перед каждым релизом проверить:
- Gradle signingConfig и фактическую конфигурацию workflow;
- совпадение сертификата подписи с установленной предыдущей версией;
- package/application ID;
- versionCode/versionName;
- что keystore и пароли не раскрыты;
- что APK устанавливается поверх предыдущего.

Не менять signing key без осознанного решения: Android может отказать в обновлении поверх уже установленного приложения.

## 4. Версии

В истории зафиксировано:
- 0.2.0: `versionCode 3` (рабочая запись).
- 0.3.0: заявлен `versionCode 4`.

Перед следующим релизом проверить текущие Gradle значения в репозитории. Следующий versionCode должен быть больше предыдущего опубликованного.

## 5. Релиз 0.3.0 — проверенные метаданные

- Tag: `v0.3.0`
- Commit: `077b98ef96a7c6d8afd6dd911e3fa56cdc44763e`
- Main branch был синхронизирован с этим commit.
- Release URL: https://github.com/Lucis-Caelum/TelegramTV/releases/tag/v0.3.0
- APK URL: https://github.com/Lucis-Caelum/TelegramTV/releases/download/v0.3.0/telegramtv-0.3.0.apk
- APK size: 47,086,930 bytes
- SHA-256: `b20741576361e2f9b32a6ecdb26911dbdcfa4b31e0adda828891b5572b228af4`

## 6. Релиз 0.1.0 — историческая ссылка

- Release URL: https://github.com/Lucis-Caelum/TelegramTV/releases/tag/v0.1.0
- APK URL: https://github.com/Lucis-Caelum/TelegramTV/releases/download/v0.1.0/app-debug.apk
- В декабрьской истории asset заменялся внутри того же Release/tag, поэтому URL оставался прежним.
- Не использовать эту сборку как текущую, если пользователь явно не просит проверить/восстановить её.

## 7. Рекомендуемая процедура перед публикацией

1. Проверить diff и актуальную ветку.
2. Запустить workflow.
3. Проверить все jobs и шаги, а не только зелёную галочку.
4. Проверить, что API config шаг прошёл, но не считать его доказательством успешного логина на устройстве.
5. Проверить release asset: имя, размер, digest, URL.
6. Убедиться, что tag указывает на ожидаемый commit.
7. Проверить подпись, applicationId и versionCode.
8. Установить APK поверх предыдущей версии на реальном Android TV.
9. Зафиксировать результаты hardware QA отдельно от CI.
