# HIfa Couple App

Aplicación Android nativa construida con **Kotlin** y **Jetpack Compose** para parejas, pensada para organizar la vida compartida en un solo lugar: economía, listas inteligentes, escáner local de tickets, metas, agenda y herramientas afectivas, con soporte para **accesos directos** y **widgets en pantalla de inicio**.

---

## Funcionalidades principales

- **Inicio / Dashboard**: contador de días juntos, racha diaria de conexión, lema compartido, próximo período, resumen financiero y plan semanal.
- **Economía compartida**: billeteras, registro de ingresos/egresos, servicios recurrentes con procesamiento automático y analíticas por categoría.
- **Agenda, Listas y Productos**:
  - Calendario compartido con recordatorios locales (`AlarmManager`).
  - Listas colaborativas con exportación directa al catálogo de productos.
  - Catálogo de productos (incluyendo **Frutas y verduras**) y comparativa de precios por comercio en **Economía Global**.
  - **Escáner de productos**: lectura de código de barras + doble captura fotográfica + consulta a Open Food Facts y reconocimiento OCR local.
  - **Escáner local de tickets (OCR)**: procesamiento en dispositivo con **ML Kit** y ajuste de concurrencia/filtros optimizado por SoC (**Qualcomm**, **MediaTek** y **Unisoc**).
- **Hub "Nosotros"**:
  - **Pregunta del Día** y sistema de racha.
  - **Notitas en Pareja** (dibujo en vivo + mensaje) y notas compartidas.
  - **Planes y Citas** (selección al azar e ideas).
  - **Ruletas**, **Antojos**, **Metas y Proyectos**, **Cápsula del Tiempo** y **Cuadernos Markdown**.
  - **Calendario Menstrual**: proyecciones, ventana fértil, registro de pastilla doble (`×2`) y calibración algorítmica configurable.
- **Accesos directos (App Shortcuts)**:
  - `Ciclo` (Calendario Menstrual)
  - `Notitas` (Notitas en Pareja)
  - `Días juntos` (Dashboard)
- **Widgets de pantalla de inicio (Jetpack Glance)**:
  - **Notitas en Pareja**: muestra la notita enviada a tu pareja y la recibida (con miniatura del dibujo).
  - **Días Juntos**: contador en vivo, fecha de inicio, racha y lema.
  - **Ciclo Menstrual**: próximo período, ovulación y registro del día.

---

## Stack técnico

- **Lenguaje**: Kotlin `2.2.10`
- **UI**: Jetpack Compose + Material 3 (`Compose BOM 2026.02.01`)
- **Widgets**: Jetpack Glance `1.2.0` (`glance-appwidget`, `glance-material3`)
- **Red y Serialización**: Retrofit `3.0.0`, OkHttp `5.5.1`, `kotlinx.serialization` `1.9.0`
- **Cámara y Visión**: CameraX `1.7.0`, ML Kit Barcode Scanning, ML Kit Text Recognition, ML Kit GenAI Prompt
- **Persistencia y Background**: DataStore Preferences, WorkManager `2.12.0`, Coil `3.3.0`, Media3 `1.11.1`
- **SDK**: `compileSdk 37` · `targetSdk 37` · `minSdk 26` · AGP `9.5.3` · Gradle `9.6.0`

---

## Compilación local y pruebas

### Requisitos
- Android Studio reciente (con JDK 21) o JDK 21 + Android SDK Platform 37.

### Comandos útiles

```bash
# Ejecutar pruebas unitarias
./gradlew :app:testDebugUnitTest

# Compilar APK Debug
./gradlew :app:assembleDebug

# Compilar APK Release (optimizado con R8)
./gradlew :app:assembleRelease
```

---

## CI/CD y Releases en GitHub Actions

El repositorio incluye dos workflows en `.github/workflows/`:

1. **Android CI** (`android-ci.yml`):
   - Se ejecuta en cada `push` y `pull_request` sobre `main`.
   - Corre `:app:testDebugUnitTest`, `:app:lintDebug` (o `:app:assembleDebug`) y publica el `app-debug.apk` como artifact de compilación.
2. **Release Android APK** (`release.yml`):
   - Se dispara al crear un tag `v*` (por ejemplo `v1.0.0`) o manualmente desde la pestaña **Actions → Release Android APK → Run workflow**.
   - Ejecuta los tests unitarios, compila `:app:assembleRelease` y `:app:bundleRelease`, firma los artefactos y publica automáticamente una **GitHub Release** con el `.apk`, el `.aab` y el `mapping.txt` de R8 adjuntos (sin subir binarios pesados al árbol de Git).

### Secrets opcionales para firma persistente de Release

Si querés que el workflow firme la release con tu propio keystore (en lugar de usar una clave efímera generada por CI), configurá estos secrets en **Settings → Secrets and variables → Actions**:

| Secret | Descripción |
| --- | --- |
| `RELEASE_KEYSTORE_BASE64` | Archivo `.jks` / `.keystore` codificado en Base64 (`base64 -w 0 tu-keystore.jks`) |
| `RELEASE_KEYSTORE_PASSWORD` | Contraseña del keystore |
| `RELEASE_KEY_ALIAS` | Alias de la clave |
| `RELEASE_KEY_PASSWORD` | Contraseña de la clave |
