# AirBridge 3.2.0 — полная сборка APK

Это исходный проект, а не скомпилированный APK. minSdk = 24; сохранены исходные версии библиотек, package ID, Kotlin/Compose и все три ABI: armeabi-v7a, arm64-v8a, x86_64. Для работы AirPlay обязательны четыре нативные зависимости, которые скрипт bootstrap-native.sh восстанавливает по оригинальным gitlink-ревизиям. Android SDK/NDK и эти зависимости требуют доступа к сети при первой сборке. В контейнере сборка не завершилась: `java.net.UnknownHostException: services.gradle.org`; SDK/NDK также отсутствуют.

## Вариант A — GitHub Actions (рекомендуется)

Загрузите содержимое AirBridge-3.2.0 в корень своего существующего репозитория (не ZIP и не папку-обёртку). Сохраните скрытую папку .github, gradle/wrapper и scripts. Actions -> Build AirBridge APK -> Run workflow. После успешной сборки скачайте артефакт AirBridge-3.2.0-universal. Дополнительный workflow Build AirBridge Windows EXE собирает Windows sender; он не обязателен для APK. На main будет debug APK, если не настроены секреты подписи. Не создавайте тег, пока не настроена постоянная подпись.

## Вариант B — локально в Ubuntu 24.04 / WSL2 x86_64

Если WSL отсутствует, в PowerShell администратора выполните `wsl --install -d Ubuntu-24.04`, завершите установку и перезагрузитесь, если Windows попросит. При первом запуске Ubuntu создайте локального пользователя. Если WSL уже установлен, можно использовать совместимый Ubuntu с Java 21.

Сохраните ZIP на Windows как `D:\AirBridge\AirBridge-3.2.0-Full-Build-source.zip`. В терминале Ubuntu:

```bash
sudo apt update
sudo apt install -y openjdk-21-jdk git curl unzip python3 build-essential perl pkg-config ca-certificates
mkdir -p ~/airbridge-full-build
unzip /mnt/d/AirBridge/AirBridge-3.2.0-Full-Build-source.zip -d ~/airbridge-full-build
cd ~/airbridge-full-build/AirBridge-3.2.0
bash scripts/build-full-linux.sh /mnt/d/AirBridge/dist
```

Подтвердите лицензии Android SDK в интерактивных запросах, если согласны. Сценарий загружает официальные Linux command-line tools с проверкой SHA-256, использует отдельный Linux SDK и Gradle cache в ~/.local/share/airbridge, ставит API 37.0, NDK 27.0.12077973, CMake 3.22.1, Build Tools 36.0.0; затем восстанавливает нативные зависимости и запускает Gradle. Windows SDK на D: не меняется. Для Linux-кэша и сборки требуется значительное свободное место; исходники следует держать в Linux FS, а не на /mnt/d. Первая загрузка требует Интернета. Можно задать AIRBRIDGE_LINUX_SDK для уже подготовленного Linux SDK и GRADLE_USER_HOME для кэша. Не используйте Windows SDK в этих переменных.

При успехе APK, SHA-256 и лог сохранятся в D:\AirBridge\dist. При ошибке лог остаётся там же. Сборка использует оригинальную подпись проекта, если корректно заданы переменные AIRBRIDGE_KEYSTORE и пароли; иначе применяется debug key Gradle. Не переносите ключ и пароли в ZIP или публичный GitHub. Не удаляйте установленный APK при конфликте подписей до получения проверенного нового APK.

## Проверка

Скрипт проверяет наличие манифеста, DEX, JNI libairplay_native.so и libc++_shared.so, совпадение наборов библиотек и ELF-архитектур для трёх ABI, подпись через apksigner и SHA-256. Это не заменяет запуск на Android TV или тестирование AirPlay/Cast/Miracast. Локально проверены синтаксис bash, source preflight и валидатор на синтетических заголовках; реальный APK не создан. Сценарий Linux/WSL добавлен, его полное выполнение не проверено из-за отсутствия доступа к SDK и Gradle.
