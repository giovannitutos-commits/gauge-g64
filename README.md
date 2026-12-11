# Gauge G6.4 — app Android

App "Gauge Wi-Fi OTA" do manômetro G6.4 (ESP32 + GC9A01, MED17.4.2).
Configura as telas do gauge, envia o perfil por Wi-Fi e instala
firmware OTA.

## APK

Cada push na `main` gera o APK automaticamente pelo GitHub Actions
e publica em [Releases](../../releases). Baixe o `app-debug.apk`
da release mais recente e instale no celular.

## Compilar localmente

Abra a pasta no Android Studio (JDK 17, AGP 9.1.1, Gradle 9.3.1,
compileSdk/targetSdk 37 — Android 17)
e gere o APK debug. Esse APK de depuração não é assinado para publicação
na Play Store.
