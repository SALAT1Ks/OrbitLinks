# OrbitLinks

Минималистичный **2×2 сотовый виджет** и **120 Гц оверлей** для рабочего стола Android / Samsung One UI 8 в стиле облака иконок Apple Watch — для быстрого запуска веб-ссылок в выбранном браузере и под нужным Google-аккаунтом.

## Возможности

- **Виджет 2×2 (Jetpack Glance, `SizeMode.Exact`):**
  - 6 внешних круглых ячеек вокруг прозрачной центральной кнопки-хаба.
  - Прозрачная стеклянная подложка с настройкой альфы (`0%–92%`) и адаптацией под светлую/тёмную тему и Dynamic Color.
  - Независимый выбор позиции для каждой ссылки в круговой сетке (`Верх`, `Право-верх`, `Право-низ`, `Низ`, `Лево-низ`, `Лево-верх`), режим **«Расставить»** на превью и быстрое добавление по тапу на пустой `+`.
- **120 FPS оверлей (`HoneycombOverlayActivity`):**
  - Размытие рабочего стола за окном (`FLAG_BLUR_BEHIND`, `blurBehindRadius = 60`) с автоматическим фолбэком на полупрозрачное затемнение, если системный блюр отключён.
  - Все сохранённые ссылки выстроены по гексагональной спирали с 2D pan + инерцией (`DecayAnimationSpec`) + пружинным возвратом (`spring`) и real-time fish-eye масштабированием через `graphicsLayer`.
- **Умный запуск ссылок (`LaunchLinkActivity`):**
  - Список всех установленных браузеров устройства (Chrome, Samsung Internet, Firefox и др.) с реальными иконками.
  - Опциональный параметр `authuser` для доменов Google и YouTube (`*.google.com`, `youtube.com`, `youtu.be`).
  - Безопасный фолбэк на системный браузер с уведомлением, если выбранный браузер был удалён.
- **Локальное кэширование иконок:**
  - Автоматический парсинг `apple-touch-icon` / `icon` из HTML (с фолбэком на Google S2 / DuckDuckGo), загрузка через Coil 3 / OkHttp, выбор фото из галереи (`PickVisualMedia`) или цветная монограмма.
  - Готовые круглые PNG сохраняются во внутреннее хранилище (`filesDir/favicons/`), поэтому виджет никогда не делает сетевых запросов при отрисовке.
- **Adaptive Icon & One UI 8 Themed Icons:**
  - Векторная адаптивная иконка со слоем `<monochrome>` для системной цветовой палитры Samsung One UI 8.

## Стек и требования

- **Android:** `minSdk = 34` (Android 14+), `compileSdk = 36`, `targetSdk = 36` (ориентировано на Android 16 / Samsung One UI 8).
- **Язык и UI:** Kotlin, Jetpack Compose, Material 3 (Dynamic Color).
- **Виджет:** Jetpack Glance (`glance-appwidget`, `glance-material3`).
- **Хранение данных:** Jetpack DataStore Preferences + `kotlinx.serialization` (JSON), без Room/SQLite.
- **Сеть и изображения:** Coil 3, OkHttp.

## Сборка из исходников

```bash
./gradlew assembleDebug
```

Для запуска модульных тестов:

```bash
./gradlew testDebugUnitTest
```

Готовый APK появится по пути:
`app/build/outputs/apk/debug/app-debug.apk`

## Установка

Готовые сборки (если опубликованы) доступны в разделе [Releases](https://github.com/SALAT1Ks/OrbitLinks/releases).
После установки добавьте виджет **OrbitLinks Соты 2×2** на рабочий стол или нажмите **«На экран»** в настройках внешнего вида внутри приложения.

---

Создано совместно с **Antigravity** (Google DeepMind).
