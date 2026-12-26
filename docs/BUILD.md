# Сборка Artisha Connect с нуля

Ниже — окружение и команды, которыми собран релиз 1.8.0-experimental (декабрь 2026). Сборка libbox не менялась относительно 1.0.0; добавлены Rust-ядро artisha-core (экспериментальное), SnakeYAML, флаги, CameraX 1.4.2 и ML Kit Barcode Scanning 17.3.0. В 1.6.x новых зависимостей нет: Quick Settings tile, auto-select, kill switch, quota-заголовки, power-компонент и снежинки сделаны на существующих API.

## 1. Инструменты

| Компонент | Версия / путь в сборочной среде |
|---|---|
| ОС | Windows 11 x64, PowerShell 7 |
| JDK | Eclipse Temurin 17 (`C:\Android\jdk17`) |
| Go | 1.27.4 (windows/amd64) |
| Android SDK | `C:\Android\Sdk` |
| Platform | `platforms;android-36` |
| Build-tools | `36.0.0` (Gradle также поставил 35.0.0 для AAR-метаданных) |
| NDK | `28.0.13004108` |
| gomobile / gobind | `github.com/sagernet/gomobile v0.1.13` |
| Gradle | 8.14.3 (wrapper в проекте) |
| Android Gradle Plugin | 8.11.1 |
| Kotlin / Compose compiler | 2.1.21 |
| Compose BOM | 2025.05.01 |
| Robolectric / Roborazzi | 4.14.1 / 1.5.0 |
| CameraX | 1.4.2 (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`) |
| ML Kit Barcode Scanning | 17.3.0 (встроенная офлайн-модель, только QR) |

Переменные для сборки:

```powershell
$env:JAVA_HOME = 'C:\Android\jdk17'
$env:ANDROID_HOME = 'C:\Android\Sdk'
$env:ANDROID_SDK_ROOT = 'C:\Android\Sdk'
$env:ANDROID_NDK_HOME = 'C:\Android\Sdk\ndk\28.0.13004108'
$env:PATH = "C:\Android\jdk17\bin;C:\Users\$env:USERNAME\go\bin;C:\Android\Sdk\ndk\28.0.13004108\toolchains\llvm\prebuilt\windows-x86_64\bin;$env:PATH"
```

## 2. Официальный libbox 1.14.10

Ядро не берётся из сторонних APK/AAR. Используется официальный тег `v1.14.10` репозитория `SagerNet/sing-box` (commit `b6687472371b340a3eb800beeba34d899c5df659`). Точная копия исходника лежит в [`upstream/sing-box-1.14.10.tar.gz`](../upstream/sing-box-1.14.10.tar.gz).

```powershell
go install github.com/sagernet/gomobile/cmd/gomobile@v0.1.13
go install github.com/sagernet/gomobile/cmd/gobind@v0.1.13

git clone --depth 1 --branch v1.14.10 https://github.com/SagerNet/sing-box.git sing-box-src

# Upstream-сборщик пишет libbox.aar и libbox-legacy.aar в текущий каталог,
# поэтому для каждого ABI использовался отдельный git worktree:
foreach ($arch in 'arm64', 'amd64', 'arm') {
    $dir = "sing-box-src-$arch"
    git -C sing-box-src worktree add --detach $dir HEAD
    Push-Location $dir
    go run ./cmd/internal/build_libbox -target android -platform "android/$arch"
    Pop-Location
}
```

Получаются три основных AAR (`libbox.aar`, API 24; `libbox-legacy.aar` не используется):

| Архитектура | ABI внутри AAR |
|---|---|
| `android/arm64` | `arm64-v8a` |
| `android/amd64` | `x86_64` |
| `android/arm` | `armeabi-v7a` |

Объединение в один AAR без пересборки классов и `.so`:

```powershell
python scripts/merge-libbox.py `
  sing-box-src-arm64\libbox.aar `
  sing-box-src-amd64\libbox.aar `
  sing-box-src-arm\libbox.aar `
  app\libs\libbox.aar
```

Ожидаемый SHA-256 universal AAR: `ecc25db885ca435b74502fc9a3484c9a7edffdbad9cf25e3ee193ef9b9d4def4` (84 409 179 байт). В собранной среде сборщик использовал стандартные upstream-теги, включая `with_gvisor`, `with_quic`, `with_wireguard`, `with_utls`, `with_naive_outbound`, `with_clash_api`, `with_usbip`, `with_openvpn`, `with_openconnect`, `http2legacy`, `with_tailscale`.

## 3. Сборка приложения

В корне проекта уже есть `gradlew.bat`, `gradle/wrapper/*`, `app/libs/libbox.aar`, `upstream/`, ресурсы и тесты. Создайте `local.properties`:

```properties
sdk.dir=C\:\\Android\\Sdk
```

Для подписи положите в корень `keystore.properties`:

```properties
storeFile=app/artishavpn-release.jks
storePassword=…
keyAlias=artishavpn
keyPassword=…
```

Команды:

```powershell
cd C:\ArtishaVPN
.\gradlew.bat --console=plain testDebugUnitTest
.\gradlew.bat --console=plain assembleRelease
```

Готовые APK появятся в `app\build\outputs\apk\release\`:

- `app-universal-release.apk` — все три ABI;
- `app-arm64-v8a-release.apk` — для современных телефонов (рекомендуется);
- `app-armeabi-v7a-release.apk`, `app-x86_64-release.apk` — вспомогательные.

Debug-вариант: `.\gradlew.bat assembleDebug` (пакет `com.artisha.vpn.debug`, ставится рядом с release).

### R8 / ProGuard

`app/proguard-rules.pro` сохраняет классы `io.nekohasekai.libbox.**` и `go.**` (JNI/gomobile). Release собирается с `isMinifyEnabled=true` и `isShrinkResources=true`; после сборки полезно проверить APK через `apksigner verify` и `aapt2 dump badging`.

## 4. Тесты и скриншоты

```powershell
.\gradlew.bat --console=plain testDebugUnitTest
```

- `CoreLogicTest` — 12 тестов: парсинг подписки S-UI, share-ссылок и base64, генерация конфигураций, форматтеры, маскировка секретов, троттлинг и история «Пульса узла».
- `Features16Test` — 4 теста: auto-select (`selector.default=auto`, interval `3m`), разбор `Subscription-Userinfo`/`Profile-Update-Interval` и фолбэк 24 ч, opt-in-поля новых настроек и модели подписки, `formatByteRate`; пишет `app/build/test-configs/auto-select.json`.
- `SnowfallSeasonTest` — 3 теста: снежинки активны в декабре и 1–19 января, выключаются 20 января 2027 в 00:00 по локальному времени, следующая граница — 20 января или 1 декабря.
- `ImportFormatsTest` — 8 тестов: Clash/Mihomo YAML (все поддерживаемые типы), Clash JSON, sing-box endpoints, SIP008, WireGuard `.conf`, новые share-схемы, base64 YAML, Xray JSON-конвертер; собирает тестовые конфиги в `app/build/test-configs/`.
- `ServerLocationsTest` — 3 теста: определение Швеции/Финляндии по названию, городу и эмодзи, по TLD/поддомену, фирменному хосту; неизвестные локации и ложные совпадения коротких алиасов.
- `UpdateManifestTest` — 5 тестов: разбор `latest.json`, выбор ABI-split/universal, сравнение `versionCode`, отказ от HTTP и некорректных SHA-256, расчёт SHA-256 байтов и файла.
- `SupportLinksTest` — 2 теста: официальные контакты поддержки (`@artishadev`, `artproduction.community@gmail.com`), HTTPS-ссылки сайта и путь входа в личный кабинет `/auth/google`.
- `ScreenshotTest` — 20 Roborazzi/Robolectric-тестов: рендер всех экранов в 412×915 dp ×hdpi (`824×1830`): новая кольцевая кнопка и авто-строка (`01`), отключённое состояние (`02`), «Локации» с остатком трафика (`04`), «Защита» с kill switch (`05`), импорт с QR (`10`), шит обновления с тремя полными пунктами (`11`), логотип (`13`), пинг «… мс» (`14`), Финляндия (`15`), QR-сканер (`16`, без камеры — разметка на демо-фоне) авто-режим (`17-home-auto-selected.png`) экран «Документы → Пользовательское соглашение» (`18-legal-agreement.png`), карточка монитора ОЗУ (`19-memory-monitor.png`) и раскрытый список OTA-отката (`20-rollback-list.png`). Результаты складываются в `app\build\screenshots\*.png`.
- `ExperimentalNoticeTest` — 2 теста; `SupportLinksTest` — 2; `UpdateManifestTest` — 5; `RollbackTest` — 2 теста (разбор GitHub Releases, фильтр draft/OTA, дата и минимальный versionCode 4). Итого **61** Kotlin-тест. Rust: `cargo test --workspace` — **19** тестов (12 parity + 7 extended); JNI host probe — 7 native-методов. Пересборка `.so`: `rust\scripts\build-android.ps1` (NDK 28, три ABI).
- В офлайн-среде Robolectric можно направить на локальную папку с `android-all-instrumented-15-robolectric-12650502-i7.jar`: `ROBOLECTRIC_DEPENDENCY_DIR=<папка>` (Gradle включает `robolectric.offline/dependency.dir`). 
- Robolectric требует однократного скачивания android-all jar из Maven (~150–190 МБ), поэтому первый запуск тестов дольше.

### Боевой прогон конфигурации

Для проверки реального туннеля без Android-устройства можно взять сгенерированный `ConfigBuilder` JSON, заменить `inbounds` на локальный `mixed`-inbound и запустить официальный desktop `sing-box 1.14.10`, а затем выполнить запрос через SOCKS5 к `https://api.ipify.org`. Именно так проверены все 7 профилей Artisha Connect — подробности и результаты в [`TEST-REPORT.md`](TEST-REPORT.md) и [`live-e2e-results.json`](live-e2e-results.json).

## 5. Проверка APK

```powershell
& 'C:\Android\Sdk\build-tools\36.0.0\apksigner.bat' verify --verbose --print-certs `
  app\build\outputs\apk\release\app-universal-release.apk
& 'C:\Android\Sdk\build-tools\36.0.0\aapt2.exe' dump badging `
  app\build\outputs\apk\release\app-universal-release.apk
```

Ожидаемые признаки корректного APK:

- `Verifies`, `Verified using v2 scheme (APK Signature Scheme v2): true`;
- `package: name='com.artisha.vpn' versionCode='15' versionName='1.8.0-experimental'`;
- `native-code: 'arm64-v8a' 'armeabi-v7a' 'x86_64'`;
- внутри APK: `lib/*/libbox.so`, `assets/rules/*.srs`, `assets/licenses/GPL-3.0.txt`, шрифты Manrope.

Для OTA-версии дополнительно проверьте в `aapt2 dump xmltree ... AndroidManifest.xml`:

- `android.permission.REQUEST_INSTALL_PACKAGES`;
- `android.permission.CAMERA` и `android.hardware.camera.any` с `required=false` (сканер QR необязателен для установки);
- `com.artisha.vpn.vpn.QuickTileService` с `BIND_QUICK_SETTINGS_TILE` и intent `android.service.quicksettings.action.QS_TILE`;
- `androidx.core.content.FileProvider` с authority `com.artisha.vpn.fileprovider`, `exported=false`, `grantUriPermissions=true`;
- `com.artisha.vpn.BuildConfig` содержит `UPDATE_REPO_SLUG = "singularitypage/ArtishaVPN-updates"`, `UPDATE_MANIFEST_URL = "https://github.com/singularitypage/ArtishaVPN-updates/releases/latest/download/latest.json"` и `RUST_EXPERIMENTAL = true`.

## 6. Публикация обновления по воздуху

```powershell
# 1. Собрать и проверить
$env:JAVA_HOME = 'C:\Android\jdk17'; $env:ANDROID_HOME = 'C:\Android\Sdk'
.\gradlew.bat --console=plain testDebugUnitTest assembleRelease

# 2. Скопировать свежие docs/screenshots/*.png в docs и собрать обзорный лист; затем:
#    (скрипт создаст APK/манифест/исходники/чек-суммы в C:\...\default-workspace\ArtishaConnect-release)
.\tools\publish-update.ps1 -SkipUpload   # сухой прогон: проверить latest.json

# 3. Токен: переменная GITHUB_TOKEN либо gh auth token / Git Credential Manager.
#    Нужен публичный репозиторий singularitypage/ArtishaVPN-updates (создаётся один раз).
.\tools\publish-update.ps1              # черновик → загрузка всех ассетов → публикация latest
```

Скрипт читает версию из `app/build.gradle.kts`, `notes` — из раздела `CHANGELOG.md`, сам считает SHA-256 и размеры, не включает ключевые файлы в публичный архив исходников и публикует релиз только после загрузки всех ассетов. Подробнее — [`OTA.md`](OTA.md).
