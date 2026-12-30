# 3.2.0 — Miracast firmware tools

Added system receiver candidate discovery, Wi-Fi Direct diagnostics and explicit user-confirmed launch. No standalone Miracast sink, no new privileged APIs or network listener. 44 host policy checks passed; Android compilation and device integration remain unverified.

# 3.1.0 Cast Connect preview

Official Cast receiver integration, foreground Media3 playback, MediaSession controls, HTTPS media policy, test browser sender and registration instructions. APK/EXE compilation and real Cast sessions unverified.

# AirBridge 2.0.0 — Universal Edition Preview

Developer: Hamato Yoshi. Based on the GPLv3 AirPlay receiver by jqssun; original credits and license are retained.

## What's new in 2.0.0

- Unified Devices screen with Apple AirPlay, PC Mirror and DLNA/UPnP Preview.
- Foreground-only UPnP AV MediaRenderer: SSDP discovery, device and SCPD descriptions, SOAP AVTransport / RenderingControl / ConnectionManager subset.
- Progressive local video/audio streaming through Media3; JPEG/PNG/WebP image display. Format support depends on device codecs and sender. Play, pause, stop, seek (if seekable), playback-volume and mute commands.
- HTTP requests limited to numeric private IPv4 hosts on the TV's actual subnet. No DNS names, internet URLs, credentials, redirects, or non-HTTP schemes. Image input and decode size are bounded. The receiver is not authenticated and the traffic is not encrypted; use only on a trusted private LAN. Any device on the same subnet can send playback commands while enabled. Do not forward port 18765 or SSDP port 1900.
- Receiver stops on leaving its activity; AirPlay must be stopped before opening DLNA or PC Mirror. These are separate modes, not simultaneous receivers.
- New English, Russian and Armenian strings. Existing ARM32, ARM64 and x86_64 build configuration retained.

## Try DLNA on TV

1. Install the APK built from this version. Open AirBridge, stop the AirPlay server, then open Devices > DLNA / UPnP (preview).
2. Press Start. Connect the phone and TV to the same private IPv4 subnet (no client isolation). Allow local network access if requested. Multicast discovery requires a network that forwards SSDP.
3. From a DLNA controller app, select **AirBridge DLNA** as renderer and send a local file served over HTTP by its numeric IPv4 address. Try MP4/H.264, MP3, or JPEG first. No Internet URLs or redirects are accepted. The local media server should support HTTP byte ranges for seeking.
4. Use the sender or the TV's Play/Pause button. Stop closes the receiver and playback. Use Back to return to Devices.

DLNA implementation is a preview, not DLNA-certified. UPnP GENA event subscriptions, playlist/NextURI, protected media, HLS/DASH, remote HTTPS URLs, and full DLNA profile negotiation are not implemented. Controllers that require event subscriptions or nonnumeric hostnames may not work. Miracast, Google Cast, native Windows EXE and simultaneous reception are not implemented. PC Mirror is still the earlier Windows PowerShell preview, without audio or encryption.

## Build and verification

Use the included `.github/workflows/apk.yml` (Ubuntu 24.04, Java 21, explicit Android SDK setup). Upload the entire extracted project to the repository root, including hidden `.github` and `.gitignore`, not the enclosing folder or ZIP. Normal main-branch builds produce a debug artifact named `AirBridge-2.0.0-universal`; the APK inside is `AirBridge-2.0.0-universal-debug.apk`. Tagged releases require permanent signing secrets as documented below. Do not distribute debug builds as production releases. Different signing keys may require uninstalling the old build before installing a new one.

`bash scripts/test-dlna.sh` compiles the JVM-only protocol, service-description and HTTP/SSDP server code and tests parsing, local-URL restrictions, SOAP and XML generation, and time formatting. Android SDK/NDK/Gradle build and live DLNA interoperability have not been tested in this environment; no APK is included. The test suite does not prove media playback or real multicast discovery. Previous releases' Android integrations are retained but not revalidated on hardware here.

## Prior release documentation

# AirBridge 1.8.0 — PC Edition preview

Built on the 1.7.0 project (previous AirPlay updates retained). New optional Windows screen-mirroring mode: Devices → stop AirPlay → PC Mirror → Start. The sender is `windows/PC-Mirror.ps1` (Windows PowerShell 5.1). Read [Windows instructions and limitations](windows/README.md) first. No audio, encryption, automatic discovery, or EXE; not Miracast. Only use a trusted private LAN. No changes have been made to the existing AirPlay core for this feature. The new activity is foreground-only, explicitly started, bound to the displayed IPv4 address, and closes its listener and client socket when stopped. The code is single-use, with a five-minute waiting timeout.

Validation: `scripts/test-pc.sh` passed 1,026 protocol checks including real loopback TCP, token rejection, size limits and truncated frames. No Android APK compile, Windows execution, end-to-end mirroring, or real TV test was performed in this environment. All older 1.7.0 documentation below is retained for configuration and license details; use the current 1.8.0 artifact name instead of older version examples. GitHub workflow still targets the previously successful SDK/NDK versions. Existing signing secrets remain optional for debug and mandatory for tagged releases.

---

# AirBridge 1.7.0 — Hamato Yoshi

Android TV-first fork of [AirPlay Receiver for Android](https://github.com/jqssun/android-airplay-server), based on upstream commit `a46cca0a6a1274e9e33c0e750f0f1c1eb1d881ea`. GPLv3; original documentation and credits are in `UPSTREAM-README.md`, and original source and license are retained. AirBridge is not affiliated with Apple.

## AirBridge 1.7.0 — объединённое обновление 1.4–1.7
- Security: отказ запуска при ошибке генерации PIN (вместо фиксированного 1234), PIN не выводится в уведомлении, защита кэша сопряжений мьютексом, подтверждение выключения PIN в быстрых настройках TV. По умолчанию новые установки не разрешают замену текущего отправителя; сохранённое значение не изменяется. Сброс сопряжений перезапускает сервер и отключает текущие сеансы; постоянного хранилища доверенных ключей пока нет.
- Studio: четыре раздела (главная, устройства, настройки, диагностика), опциональная анимация ожидания, затемнение при ожидании с помощью brightness окна (TV может игнорировать его). При открытии PIN, начале сеанса или уходе с главной исходная яркость восстанавливается. Lite Mode имеет приоритет над анимацией.
- Media: шаг перемотки с пульта 5/10/15/30 секунд для AirPlay Video (не зеркалирования). Сенсорный double tap сохраняет прежнее значение. Остальные media controls исходного проекта сохранены.
- Smart: опциональный локальный журнал последних 50 событий протокола (не уникальные устройства, не доказательство успешной авторизации), очистка, отключение с удалением. Журнал не содержит PIN, имён, IP. Обычные диагностические логи являются отдельными и могут содержать сетевую информацию. Ручная проверка стабильного релиза через HTTPS GitHub API; только публичный репозиторий. Автоматической установки нет.
- CI: кэш Gradle, проверка ABI и подписи, SHA256. Push main создаёт тестовый APK. Тег v1.7.0 при настроенных секретах создаёт подписанный release APK и публикует его вместе с архивом проекта. До публикации следует обеспечить доступ к полному соответствующему исходному коду по GPLv3, включая точные версии зависимостей, изменения, скрипты и лицензии. Bootstrap восстанавливает исходные gitlink-ревизии, OpenSSL 3.4.4 указан в CMake.
- Windows sender, Miracast, Google Cast и DLNA не реализованы. Не называем сборку универсальным приёмником этих протоколов. Нужны отдельные реализации и испытания.
- Android APK версии 1.7.0 и release workflow пока не проверены реальной компиляцией. Скрипт `bash scripts/test-studio.sh` прошёл: лимит истории, отбраковка неверных записей, сравнение версий. Это не Android-тест.

### Постоянный ключ подписи (необязательно для тестовой сборки)
1. Создайте собственный JKS командой `keytool -genkeypair -keystore airbridge-release.jks -alias airbridge -keyalg RSA -keysize 2048 -validity 10000`. Сохраните резервную копию ключа и пароли в безопасном месте. Не загружайте JKS в GitHub.
2. В GitHub Settings → Secrets and variables → Actions добавьте четыре repository secrets: `AIRBRIDGE_KEYSTORE_BASE64` (Base64 всего JKS), `AIRBRIDGE_STORE_PASSWORD`, `AIRBRIDGE_KEY_ALIAS`, `AIRBRIDGE_KEY_PASSWORD`. В PowerShell Base64 можно получить через `[Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path airbridge-release.jks)))`.
3. Сборки main будут подписываться этим ключом при его наличии. Старые APK с другой debug-подписью не обновятся поверх установленного приложения; потребуется удалить их один раз, потеряв настройки. Не удаляйте рабочее приложение до получения нового APK.
4. После проверки APK создайте тег `v1.7.0` на нужном коммите. Workflow соберёт подписанный release и опубликует GitHub Release. Для приватного репозитория проверка обновлений без авторизации не сработает.

## Новое в 1.3.0 — Latency Update
- Профили задержки Custom (по умолчанию, сохраняет ручные настройки), Fast (немедленный вывод, адаптивный аудиобуфер p85, Oboe low latency), Balanced (планирование кадров, p95, Oboe low latency), Stable (планирование кадров, p99, Oboe power saving). Профили не меняют разрешение или FPS. Переключение перезапускает сервер и может прервать текущий сеанс. В режиме Custom действуют расширенные настройки.
- Планировщик ограничивает время назначения кадра на будущее 40 мс (80 мс в Stable), перепривязывает локальные часы при больших скачках PTS или отставании более 80 мс. Это не предел общей задержки AirPlay и не общие часы аудио/видео. Сжатые кадры намеренно не отбрасываются новым механизмом.
- Обработка изменения формата выходного буфера MediaCodec продолжает drain, сброс счётчика статистики с монотонными часами, отдельный счётчик перепривязок в диагностике. Аудиопрофиль применяется до подключения нового native engine.
- Проверка чистой Kotlin-логики: `bash scripts/test-latency.sh`. APK 1.3.0 и реальная задержка не проверены. Нативный протокол и исходные версии зависимостей сохранены.

## Новое в 1.2.0 — Performance Update
- Lite Mode (Auto / On / Off): Auto включается для фактического 32-битного процесса или системного low-RAM флага Android. Вручную можно изменить режим независимо от качества. Смена Lite Mode перезапускает активный сервер через существующий механизм настроек.
- Lite отключает анимацию ожидания, обновляет отображение сети раз в 10 секунд вместо 3, убирает анимированный скролл диагностики. Сам mDNS мониторинг 1.1.0 не замедляется. В настройках рекомендуется 720p30 для слабых устройств, без принудительного изменения сохранённого качества.
- Lite освобождает EGL/SurfaceTexture после завершения зеркалирования, при следующем сеансе создаётся новый pipeline с текущей поверхностью. Автоматический запрос максимального operating rate отключён, явные настройки пользователя сохранены.
- Повторно используется MediaCodec.BufferInfo, кэшируются списки декодеров на срок жизни селектора, release вызывается даже после ошибки stop. GL cleanup при исключениях и корректное обновление матрицы текстуры без экрана.
- Диагностика показывает разрядность текущего процесса, не только список ABI системы. Сохранены все 3 ABI, нативные зависимости и протокол AirPlay не изменены.
- Workflow использует ту же конфигурацию SDK и runner, на которой успешно собрался AirBridge 1.0.0. Сборка 1.2.0 ещё не выполнена. Pure Kotlin: `bash scripts/test-performance.sh` и `bash scripts/test-discovery.sh`.
- Внимание: debug APK разных GitHub runners могут иметь разные подписи. При конфликте подписи потребуется удалить старую версию (настройки будут потеряны) или настроить постоянный ключ подписи. До тестирования не удаляйте рабочую версию без необходимости.

## Новое в 1.1.0
- Мониторинг Wi-Fi/Ethernet каждые 4 секунды: при смене адреса или сети обновляется mDNS, при отсутствии сети повторные попытки приостанавливаются. При восстановлении сети регистрация запускается снова. VPN не считается локальным транспортом.
- Ручная кнопка обновления обнаружения на главной и в диагностике: не перезапускает нативный сервер и не инициирует разрыв активного сеанса. Реальный разрыв сети может оборвать поток.
- Диагностика показывает состояние регистрации, тип сети, IP, количество сеансов, версию Android, ABI. Добавлено быстрое изменение имени приёмника (до 50 байтов UTF-8), настройки качества сохраняются одной транзакцией. Смена имени или профиля может потребовать перезапуска AirPlay.
- Тест чистой Kotlin-логики `bash scripts/test-discovery.sh`: 10 019 проверок политики повторных попыток, состояния и смены сетей. Требует `kotlinc` и Java. Не является тестом Android NSD или AirPlay.
- Повторная попытка локального запуска Gradle завершилась `UnknownHostException: services.gradle.org`; APK 1.1.0 локально не создан.

## Что изменено в 1.0.0
- Новый экран ожидания для TV: анимированный индикатор, имя, состояние регистрации, IP активной сети, профиль качества и PIN. Управление D-pad. Подключённые потоки используют оригинальный плеер.
- Быстрые настройки, четыре темы, профили 720p30/H.264, 1080p60, 4K60 и Auto; расширенные настройки сохранены. Разрешение ограничивается возможностями декодера, частота и задержка не гарантируются.
- Английский, русский и армянский для нового интерфейса; старые расширенные настройки и плеер пока используют английские строки.
- PIN включён по умолчанию (исходный PIN-механизм отмечен как beta). Повторная регистрация mDNS с ограниченной задержкой, отображение статуса, попытка восстановления foreground service после завершения системой через START_STICKY. Автозапуск может ограничиваться Android/прошивкой.
- Новый ID `io.github.hamato.yoshi.airbridge`. JNI namespace оставлен оригинальным для сохранения совместимости. Universal ABI: armeabi-v7a, arm64-v8a, x86_64.

## Сборка на GitHub (без секретов)
1. Создайте новый репозиторий `AirBridge` и загрузите **содержимое** этого каталога, включая `.github`, `gradle` и `scripts` (удобнее через Git).
2. В Actions выберите **Build AirBridge APK** → Run workflow. При push в main сборка также запускается автоматически.
3. Если сборка успешна, скачайте artifact `AirBridge-1.7.0-universal`, распакуйте APK и установите на TV. Это тестовый APK с debug-подписью, не релиз для публикации.

## Локальная сборка
Linux, JDK 21, Android SDK platform `android-37.0`, NDK 27.0.12077973, CMake 3.22.1, Git, Python 3, рабочий доступ в интернет. Команды:
```sh
bash scripts/bootstrap-native.sh
bash gradlew assembleDebug
python3 scripts/check-apk.py app/build/outputs/apk/debug/app-debug.apk
```
Скрипт восстановления загружает отсутствующие git-подмодули по точным gitlink из исходного upstream commit. Никакие внешние версии не выбираются произвольно. Для Windows можно использовать WSL2 или GitHub Actions.

## Статус проверки
Исходный ZIP не содержал четырёх нативных git-подмодулей. В среде редактирования отсутствовали Android SDK/NDK и доступ к GitHub; сборка APK 1.3.0 и физические тесты не выполнены. Сборка 1.0.0 на GitHub Actions прошла успешно. Версии AGP/Gradle/SDK сохранены из оригинала, их доступность нужно проверить в CI. Скрипты и структура ресурсов проверяются отдельно. Для публикации нужно подписать release собственным ключом и соблюдать GPLv3, включая предоставление соответствующего исходного кода с зависимостями и сведениями о лицензиях.

## Не реализовано / ограничения
- Не подтверждены 4K60, задержка, синхронизация, совместимость конкретных TV и версия Android; сохранён upstream minSdk 23, upstream документирует Android 7+.
- Нет собственной реализации trusted devices, Miracast, DLNA, динамической смены качества во время сеанса. Нет обхода DRM. Отдельного автоматического лечения рассинхронизации нет.
- mDNS ready означает подтверждение регистрации Android, а не гарантированное обнаружение iPhone. USB ready означает наличие интерфейса.
- Android может не восстановить принудительно остановленное приложение; START_STICKY — попытка восстановления, не гарантия.
