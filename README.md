# Aeroify Android

**Piloto v0.3.0 · API 27+ (Android 8.1 o posterior).**

Aeroify es una interfaz Android independiente para controlar las sesiones multimedia que exponen reproductores oficiales instalados en el dispositivo. No modifica las aplicaciones de origen, no solicita sus contraseñas, no distribuye música ni elimina anuncios, licencias o restricciones de suscripción. No requiere root.

## Qué incluye esta versión

- Conexión a sesiones multimedia de Android con permiso explícito del usuario.
- Selección automática o manual de sesión, visualización de título, artista y portada cuando se expongan en la sesión.
- Reproducir, pausar, avanzar, retroceder y buscar posición si el reproductor anuncia que admite el control correspondiente.
- Lanzamiento de las aplicaciones oficiales de Spotify, YouTube Music, Apple Music, Deezer, TIDAL y Amazon Music (deben estar instaladas). Búsqueda directa únicamente en sesiones que anuncien soporte; en otro caso se abre la aplicación.
- **Studio:** fondos de la galería, cinco colores editables, oscurecimiento, opacidad, esquinas redondeadas y marco neón.
- Temas iniciales Aero Lagoona Aqua, Aero Lagoona Lima, Midnight y Sunset. El paisaje Aero Lagoona está integrado en la app.
- **Temas:** consulta del manifiesto público de spicetify/spicetify-themes, selección de variantes, importación de paletas INI o variables CSS `--spice-*` y exportación INI.
- Importa colores, no interfaces completas: CSS de escritorio, scripts, fuentes y extensiones no se ejecutan. Exporta solo colores, no fotografías ni parámetros del Studio.

Aeroify no está afiliado a los proveedores mencionados ni a Spicetify. Su código fuente es MIT; las marcas y el catálogo pertenecen a sus respectivos titulares.

## Espacio musical personalizado (v0.3.0)

La interfaz original de Aeroify tiene un inicio con playlists, canciones guardadas y álbumes vinculados, navegación inferior, minirreproductor persistente y vista completa al tocar la portada o el título. Studio, Temas, Inicio, Buscar, Biblioteca y los detalles comparten el fondo, los colores y el marco neón seleccionados. La búsqueda usa Spotify Search con paginación por tipos. Las playlists accesibles y los álbumes tienen una vista de canciones, con enlaces a Spotify. No se reproduce ni descarga audio dentro de Aeroify, no se copian las interfaces oficiales ni se modifica el APK de Spotify.

En Conexiones, el permiso de control Spotify Connect es **opcional**. Si el usuario lo autoriza (user-modify-playback-state) y cuenta con Spotify Premium y un dispositivo activo, un toque explícito puede solicitar a Spotify el inicio de una canción o contexto de playlist/álbum. Sin este permiso, Premium o dispositivo disponible, los elementos pueden abrirse en Spotify. El minirreproductor usa las sesiones de Android con el consentimiento independiente del usuario. El catálogo, la disponibilidad y los límites de autorización dependen de Spotify.

## Biblioteca personal opcional (v0.3.0)

Vista propia de Aeroify: playlists, guardados, álbumes, artistas seguidos y podcasts; mosaico o lista, filtro de la página actual, paginación y enlaces a Spotify. No recibe ni descarga audio desde la Web API; el control remoto opcional usa el reproductor oficial. La biblioteca oficial no se modifica.

1. Crea una app en https://developer.spotify.com/dashboard con acceso Web API y registra exactamente `com.systechno.aeroify://spotify-auth/callback` como Redirect URI.
2. Autoriza la cuenta de prueba en Dashboard según el nivel de acceso de Spotify. El nivel personal tiene límites de usuarios y requisitos de cuenta; para ofrecerlo públicamente se necesita el acceso correspondiente de Spotify.
3. En Aeroify, Biblioteca → Vincular Spotify, pega únicamente el **Client ID** (no el Client Secret). Autoriza los permisos de lectura en la página oficial; el control Premium es una opción adicional y requiere reautorizar si ya vinculaste la cuenta.
4. Selecciona una categoría. Toca una tarjeta para abrir su contenido en Spotify. El botón Desvincular borra la sesión local; para retirar la autorización también en Spotify usa https://www.spotify.com/account/apps/.

Autenticación OAuth 2.0 Authorization Code + PKCE: estado aleatorio, verificador de un solo uso, TLS y token de renovación cifrado con Android Keystore. No hay servidor propio. La metadata consultada y las imágenes solo se conservan temporalmente en memoria. Los errores de autorización y límites se muestran sin solicitar contraseñas ni reenviar credenciales. La cuenta no se conecta automáticamente.

El editor visual de colores ahora incluye vista previa, muestras y deslizadores RGB; los campos de búsqueda, URL y paletas tienen estilo propio con foco visible.

## Instalar el APK de prueba

1. Abre GitHub → Actions → Android pilot APK → ejecución completada.
2. Descarga el artefacto `Aeroify-0.3.0-test-APK`, extrae el APK e instálalo.
3. Conserva las aplicaciones musicales oficiales. Abre Aeroify, toca **Conectar reproductores** y lee el aviso. Otorga acceso a notificaciones únicamente si aceptas ese permiso.
4. Abre tu aplicación de música, reproduce una canción y vuelve a Aeroify. Selecciona la sesión si hay varias.
5. Prueba los controles, ve a Studio y elige una imagen o personaliza el tema. En Temas puedes importar una paleta.

El APK de depuración es para pruebas, no para publicar en Google Play. Para distribución pública, verifica los términos y obtén el acceso de Spotify que corresponda; Aeroify no sustituye al servicio oficial. Cada compilación de CI puede usar una nueva firma de depuración, por lo que una actualización podría requerir desinstalar la anterior. Para distribución estable, usar una clave de publicación propia y conservarla fuera de GitHub.

## Compilación

JDK 17, Android SDK 35 y Gradle 8.9 (Android Gradle Plugin 8.7.3).

```bash
gradle :app:assembleDebug
```

Hay un flujo de GitHub Actions listo para compilar y verificar la firma del APK. No requiere claves de Spotify. El proyecto usa vistas Android estándar y Java, sin SDK de streaming, dependencias de terceros en tiempo de ejecución ni servicios backend propios.

## Pruebas

Prueba del motor de colores:
```bash
mkdir -p /tmp/aeroify-tests
javac -d /tmp/aeroify-tests app/src/main/java/com/systechno/aeroify/ThemeEngine.java tests/ThemeEngineTest.java
java -cp /tmp/aeroify-tests com.systechno.aeroify.ThemeEngineTest
```

Además, CI ejecuta `gradle :app:testDebugUnitTest` para verificar el parser de biblioteca con datos ficticios. Ver `TESTING.md` para las pruebas de dispositivo pendientes.

## Privacidad

El permiso de acceso a notificaciones permite al sistema exponer sesiones multimedia a Aeroify. No se inspecciona, registra ni transmite el contenido de las notificaciones. Los metadatos de la sesión se utilizan solo para representar el reproductor. Los colores, selección de sesión y fondos se guardan localmente en el dispositivo. Se hacen peticiones HTTPS a raw.githubusercontent.com únicamente cuando se elige explícitamente consultar el catálogo o importar una paleta remota. Revoca el acceso a notificaciones desde los ajustes de Android cuando quieras. La biblioteca opcional solo contacta los endpoints y CDN oficiales de Spotify tras tu autorización. El token de renovación se cifra localmente con Android Keystore. No hay cuentas, anuncios, analítica ni servicios de seguimiento propios.

## Roadmap

- Validar sesiones oficiales en Android 13 (Redmi Note 13), incluyendo pausa, reanudación y pérdida de sesión.
- Mejorar accesibilidad y soporte de tamaños de pantalla, optimizar editor visual y previsualizaciones.
- Formato de tema completo con fondo opcional, autor, licencia, validación y exportación.
- Marketplace comunitario propio con manifiesto público y criterios de seguridad (sin código ejecutable).
- Versiones firmadas y reproducibles.

## English

Aeroify is an independent Android media-session controller and theming studio, free and open source. It is not a Spotify patch or a streaming service. Try it with an official media application playing on the same phone. The pilot supports local background images, built-in themes, a Spicetify palette importer and basic transport commands, subject to the capabilities of each exposed media session.
