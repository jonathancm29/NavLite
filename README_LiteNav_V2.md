# README - Proyecto LiteNav (Versión Redmi 5A)

Este documento detalla las especificaciones técnicas y requisitos para el desarrollo de LiteNav, una aplicación de navegación nativa optimizada específicamente para dispositivos con recursos limitados, como el **Xiaomi Redmi 5A** con **Android 8.0 Oreo**.

## 1. Perfil del Dispositivo Objetivo
* **Modelo:** Xiaomi Redmi 5A.
* **Sistema Operativo:** Android 8.0 (Oreo) / API 26.
* **Procesador:** Qualcomm Snapdragon 425 (Quad-core 1.4 GHz).
* **Memoria RAM:** 2 GB.
* **GPU:** Adreno 308.

## 2. Stack Tecnológico y Arquitectura
* **Lenguaje:** Kotlin 1.9+.
* **Interfaz de Usuario (UI):** XML Layouts (Android Views). *Nota: Se prefiere XML sobre Jetpack Compose para maximizar la eficiencia en este hardware específico.*
* **Arquitectura:** MVVM (Model-View-ViewModel).
* **Persistencia:** Room Database para gestión local (offline) de fotomultas.
* **Motor de Mapas:** Mapbox Maps SDK para Android (Versión recomendada: 9.7.2).

## 3. Configuraciones Críticas de Optimización
### Gestión de Memoria
* Añadir `android:largeHeap="true"` en el `AndroidManifest.xml`.
* Uso de **ProGuard/R8** para reducir el tamaño del APK y optimizar el bytecode.

### Rendimiento del Mapa
* **Estilo del Mapa:** Desactivar capas de edificios 3D, sombras y texturas de terreno.
* **Frecuencia de Actualización:** Limitar el renderizado a 30 FPS.
* **Marcadores:** Utilizar iconos vectoriales simples en lugar de modelos complejos.

## 4. Funcionalidades Core y Lógica
### Sistema de Velocidad y Ubicación
* **Source:** `Location.speed` del Fused Location Provider.
* **Filtro:** Promedio móvil para suavizar la visualización del velocímetro.
* **Intervalos:** Actualización de GPS ajustable (2s en movimiento, 10s detenido).

### Alertas de Fotomultas
* **Búsqueda Espacial:** Consultas SQL en Room limitadas por cuadrantes geográficos (Bounding Box).
* **Notificaciones:** Uso de `SoundPool` para alertas auditivas de baja latencia.

## 5. Requisitos de Desarrollo
* Configurar `MAPBOX_DOWNLOADS_TOKEN` en `gradle.properties`.
* Permisos: `ACCESS_FINE_LOCATION` y `FOREGROUND_SERVICE_LOCATION`.
* Uso de `Foreground Service` para navegación ininterrumpida.
