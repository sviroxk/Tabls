# Tabls
 
[Установить Tabls для Android](https://github.com/sviroxk/Tabls/releases/latest) · [Как пользоваться](PREVIEW.md)

Для установки скачайте файл с расширением APK из раздела Assets. Артефакт Tabls-unsigned служит только для последующей подписи.

Калькулятор инвестиций для Android 8 и новее. Основные расчёты и история работают без регистрации и интернета. Приложение написано на Kotlin и Jetpack Compose. Ядро расчёта сделки использует C++23.

## Как получить APK на телефоне

1. Войди в GitHub и открой [Actions → Tabls APK](https://github.com/sviroxk/Tabls/actions/workflows/android.yml).
2. Выбери последний запуск на ветке **main** с зелёной галочкой. Чтобы собрать заново, нажми **Run workflow**, выбери **main** и подтверди **Run workflow**.
3. На странице успешного запуска внизу найди **Artifacts → Tabls-Android**. Скачай ZIP и распакуй его.
4. На Android открой **Tabls.apk** и подтверди установку.

При каждом push в main запускается тот же процесс. Не нужны аккаунт Expo, Expo Go, Google, Supabase или секреты GitHub. Если репозиторий показывает кнопку **Enable workflows**, владелец должен включить Actions. При красном крестике открой **Build and verify Android APK**, затем шаг с ошибкой.

Этот способ выдаёт отладочную сборку с идентификатором `kg.tabls.preview`. У нового исполнителя GitHub ключ отладочной подписи может отличаться. Если Android отклоняет обновление, сначала открой в старой версии «Ещё → Сохранить JSON» и проверь файл. Затем удали старую версию, установи новую и восстанови JSON. Удаление приложения стирает локальную историю. Файл резервной копии не зашифрован.

## Что проверяет сборка

- Финансовое ядро C++ и 16 калькуляторов, включая расчёт минимальной комиссии за каждый ордер.
- Частичная продажа, пользовательские тарифы и восстановление данных.
- Импорт CSV, формирование XLSX и CSV.
- Подпись, целостность архива, выравнивание APK и присутствие нативной библиотеки для arm64-v8a, armeabi-v7a, x86 и x86_64.

[Инструкция по калькуляторам и источникам данных](PREVIEW.md)

## Сборка на Linux

Нужны JDK 17, Gradle 8.9, g++ с C++23, unzip и Android SDK. Переменная ANDROID_HOME должна указывать на SDK. Выполни из корня проекта:

```bash
sdkmanager "platforms;android-35" "build-tools;34.0.0" "build-tools;35.0.0" "ndk;27.2.12479018" "cmake;3.22.1"
bash scripts/check.sh
```

Готовый файл появится в `dist/Tabls.apk`. Диагностика тестов находится в `app/build/reports/tests/testDebugUnitTest/index.html`.

### Дополнительный локальный вариант через Expo CLI

При установленных инструментах Android и Node.js 22+:

```bash
npm install --ignore-scripts
npm run apk
```

Скрипт вызывает модуль Android-сборки Expo CLI для существующего Gradle-проекта. Результат в `app/build/outputs/apk/debug/app-debug.apk`. Для запуска на телефоне нужен APK. Проект содержит нативный Kotlin/C++ и не запускается по QR-коду Expo Go.

### Подписанная сборка для постоянных обновлений

Создай личный ключ один раз и сохрани его и пароль вне репозитория. Для ключа используется псевдоним tabls. Не перезаписывай существующий ключ.

```bash
export TABLS_STORE="$HOME/tabls-release.p12"
if [ ! -e "$TABLS_STORE" ]; then
  keytool -genkeypair -keystore "$TABLS_STORE" -storetype PKCS12 -alias tabls -keyalg RSA -keysize 3072 -validity 10950 -dname "CN=Tabls Android"
fi
read -rs -p "Пароль ключа: " TABLS_STORE_PASS
export TABLS_STORE_PASS
npm run release
unset TABLS_STORE_PASS
```

Файл `app/build/outputs/apk/release/app-release.apk` имеет идентификатор `kg.tabls`. Для обновления нужна та же подпись и увеличенный versionCode. Рабочий процесс GitHub публикует только артефакт запуска. Публикация в GitHub Releases выполняется отдельно владельцем.
