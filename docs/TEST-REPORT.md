# Отчёт о проверке Artisha Connect 1.8.0-experimental

Дата проверок: **22 декабря 2026**, Москва (UTC+3).  
Сборка: `com.artisha.vpn` **Artisha Connect 1.8.0-experimental (versionCode 15)**, release, R8 + resource shrinking, подпись RSA-4096 / APK Signature Scheme v2 (тот же ключ, что у 1.0.0–1.7.2). `RUST_EXPERIMENTAL=true`, предупреждение при первом запуске сохранено.

## 1. Автоматические тесты

**Kotlin/JUnit/Robolectric:** `.\gradlew.bat --console=plain testDebugUnitTest` — **61 тест, 0 ошибок**:

| Набор | Тестов |
|---|---:|
| CoreLogicTest | 12 |
| Features16Test | 4 |
| ImportFormatsTest | 8 |
| SnowfallSeasonTest | 3 |
| ServerLocationsTest | 3 |
| ExperimentalNoticeTest | 2 |
| SupportLinksTest | 2 |
| ScreenshotTest | 20 (добавлены `19-memory-monitor.png`, `20-rollback-list.png`) |
| RollbackTest | 2 (разбор GitHub Releases, фильтр draft/OTA, дата, MIN_OTA_VERSION_CODE=4) |
| UpdateManifestTest | 5 |

**Rust:** `cargo test --workspace` — **19 тестов, 0 ошибок**: 12 parity (старые сценарии) + 7 extended (`auto_select` default=auto/3m, WireGuard в `endpoints`, Xray VLESS Reality+WS, WireGuard `.conf`, манифест обновлений, метаданные подписок, редакция секретов/URL).  
**JNI host probe:** `rust\scripts\jni-host-probe.ps1` — `JNI_PROBE_OK`: проверены 7 native-методов (`nativeVersion`, `nativeParseText`, `nativeBuildConfig` с autoSelect, `nativeParseUpdateManifest`, `nativeParseRemoteMetadata`, `nativeRedactLog`, `nativeSha256File`). Это хостовая JVM, не Android-устройство.

Скриншоты перегенерированы: `01` главная (новый знак, без шапки, спокойный снег), `18` соглашение, `19` карточка ОЗУ (184 МБ PSS, 4,7 из 8 ГБ, свободно 3,1 ГБ — демо-значения), `20` раскрытый список OTA-отката (текущая 1.8.0-experimental, 1.7.2, 1.5.0-experimental, предупреждение Android). 

## 2. APK 1.8.0-experimental

| Проверка | Результат |
|---|---|
| `testDebugUnitTest assembleRelease` (AGP 8.11.1, Gradle 8.14.3, JDK 17, R8) | BUILD SUCCESSFUL |
| `apksigner verify` | Verifies; APK Signature Scheme v2: true; RSA 4096; SHA-256 сертификата `ec0ccd040c9bced236a06032053a2e103cf8057285577afd73ec89489ce8ce61` |
| `zipalign -c -v 4` | Verifies |
| package / version | `com.artisha.vpn`, **versionCode 15 / versionName 1.8.0-experimental** |
| application-label | **Artisha Connect** |
| Native ABI | `arm64-v8a`, `armeabi-v7a`, `x86_64` |
| arm64-v8a APK | 32,08 МБ, SHA-256 `8e8d313acf2f2600e03b436072a70c27ca8545232364685b7e69b6710e463f04` |
| armeabi-v7a APK | 31,72 МБ, SHA-256 `a4e0398b73c81a63703831e854353323f99b74c41a03d5800be5723005886c5e` |
| x86_64 APK | 34,32 МБ, SHA-256 `7433bd1481f9e95092b1a95c36d7f3065ed501f3f46e004892b2512cffd4d8e7` |
| universal APK | 91,17 МБ, SHA-256 `c3135b8b93c6a0fbe476538aed67afa95ddcc3b6ad74a1bd693227d3d9810dec` |
| Rust libs в APK | arm64 666 664 Б; armv7 463 880 Б; x86_64 759 888 Б |

## 3. Что изменено в 1.8.0-experimental

### Rust Core 0.3.0

- `ConfigBuilder`: поддержаны `autoSelectServer` (`selector.default=auto`, `urltest.interval=3m`), WireGuard-endpoint’ы в отдельном массиве `endpoints`, новые поля `AppSettings` (`auto_select_server`, `kill_switch`, `show_memory_usage`); в Rust передаются все поля. Kotlin-обходы для авто-выбора и WireGuard удалены; при ошибке JNI остаётся Kotlin fallback.
- `xray.rs`: Xray JSON (`protocol` + `settings` + `streamSettings`) → VLESS/VMess/Trojan/Shadowsocks/SOCKS/HTTP; TLS/Reality/uTLS, ws/grpc/http/httpupgrade. `SubscriptionParser` на Android пускает Xray JSON через Rust.
- `wireguard.rs`: `.conf` с `[Interface]`/`[Peer]`, несколько peer’ов, IPv6/префиксы, MTU, PresharedKey, keepalive; используется Rust-веткой для WireGuard-конфигов.
- `updates.rs`: валидация `latest.json`, метаданные `Subscription-Userinfo`/`Profile-Update-Interval`, редакция логов и URL. JNI-методы `nativeParseUpdateManifest`, `nativeParseRemoteMetadata`, `nativeRedactLog`, `nativeSha256File`; Kotlin-вызовы с fallback.
- Rust 0.3.0 собран для трёх ABI; host probe прошёл. На реальном Android JNI-вызовы не проверялись.
- **Не перенесено (осталось Kotlin):** Clash/Mihomo YAML и Clash JSON `proxies`, дополнительные схемы `hysteria://`/SOCKS/SSH/HTTP-прокси, `ServerLocations`, сетевой fetch подписок, JSON-кодеки `AppRepository`. Прежние форматы продолжают работать через Kotlin.

### Монитор ОЗУ

- `AppSettings.showMemoryUsage=false` по умолчанию; переключатель «Показывать ОЗУ» в «Ещё → Диагностика».
- На главной при включённом переключателе — `MemoryUsageCard`: PSS текущего процесса (Compose + Rust + libbox), занято/всего/свободно по устройству, полоса заполнения; обновление раз в 2 с в `Dispatchers.IO`, разрешения не нужны. Значения в скриншоте 19 — демонстрационные.

### OTA-откат

- `AppUpdater.rollbackState` и секция «Откат версий по OTA» в шите обновлений. Загрузка по требованию: GitHub Releases API → для каждого релиза `latest.json` → фильтр `versionCode >= 4` (1.3.0+, первая OTA-версия), наличие APK для текущего ABI, без draft; сортировка по versionCode. В списке есть текущая (помечена «установлена») и более новые («новее»); скачивать можно только более старые.
- `downloadRollback`: приватная папка `rollbacks`, проверка размера, SHA-256, имени пакета, versionCode и подписи; `installRollback` открывает системный установщик (с запросом разрешения установки неизвестных приложений при необходимости).
- **Ограничение Android:** стандартный установщик обычно запрещает установку более старого APK поверх нового; приложение не использует root/hidden API/обходы. В UI прямо предупреждается, что при отказе понадобится удалить Artisha Connect (данные будут потеряны) и установить APK выбранной версии с GitHub Releases вручную. Фактический downgrade на устройстве не проверялся; на части прошивок он может не сработать.

### Сохранено

Знак «A», бренд Artisha Connect, пользовательское соглашение для РФ, снег (14 полупрозрачных снежинок, автостоп 20.01.2027 00:00), отсутствие новогодней шапки, ripple-фиксы, авто-выбор, kill switch, плитка, остаток трафика, Xray JSON-импорт, региональные правила.

## 4. OTA

Релиз **v1.8.0-experimental** (versionCode 15 > 14) опубликован: https://github.com/singularitypage/ArtishaVPN-updates/releases/tag/v1.8.0-experimental. Проверено: `latest.json` отдаёт `versionName=1.8.0-experimental`, `versionCode=15`, **383 символа notes = три полных пункта без многоточия**; `arm64-v8a` HEAD отвечает 200 и размером 33 636 526 байт; загружены все 4 APK `ArtishaConnect-1.8.0-experimental-*.apk`, `latest.json`, `SHA256SUMS.txt`, `ArtishaConnect-1.8.0-experimental-source.zip` (95 003 264 байта), `ArtishaConnect-overview.png`; `signing.zip` в публичном релизе отсутствует; локальный и публичный `latest.json` совпадают (SHA-256 `5e0838f0898b866f65f28a66bd26efacd8f98df42dd0b0b041764e97c8869f1b`). GitHub Releases API теперь возвращает **12 релизов**, начиная с v1.8.0-experimental; у всех первые пять имеют `latest.json` — список для отката сможет подтянуть новую версию и прежние OTA-сборки.

## 5. Ограничения

- Нет реального Android-устройства: не проверены загрузка `.so` и новые JNI-методы на Android, работа монитора ОЗУ, загрузка GitHub API и системный downgrade, новая иконка на лаунчере, OTA поверх 1.7.2. Проверены сборка, `aapt2`, `apksigner`, JNI host probe, Rust/Kotlin тесты и Robolectric-скриншоты.
- Юридическое соглашение — шаблон, требует проверки юристом РФ; OTA-репозиторий сохраняет техническое имя `ArtishaVPN-updates` для совместимости.
