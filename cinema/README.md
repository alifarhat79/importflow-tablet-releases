# Ali Cinema TV 1.2

Aplicación personal para Google TV y Android TV 8 o posterior. Requiere acceso al recurso SMB de la red local configurado en Disk.java. Introduce los datos en la TV. Se recomienda una cuenta de solo lectura. No subas credenciales al repositorio.

- Películas lee los vídeos de ali-videos y sus subcarpetas.
- Series agrupa las demás carpetas principales por nombre y ordena sus capítulos.
- Para usar ilustraciones locales coloca poster.jpg y fanart.jpg en la carpeta de la serie. En películas usa el nombre del vídeo con .jpg y -fanart.jpg.
- La búsqueda externa opcional comparte el título y la categoría con Cinemeta. La compatibilidad de audio y vídeo depende del dispositivo.

## Compilación local

Abre esta carpeta en Android Studio con JDK 17, Android SDK 35, Build Tools 34.0.0 y Gradle 8.9. Desde esta carpeta puedes ejecutar:

```
gradle :app:testDebugUnitTest :app:assembleDebug
```

El resultado de prueba estará en app/build/outputs/apk/debug/app-debug.apk. Las compilaciones de prueba en máquinas distintas pueden usar firmas distintas. Para actualizar, conserva una clave de firma estable o desinstala la copia anterior (se pierden los ajustes locales).
