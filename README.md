# perfil-service

App web cliente del servicio de perfil para integración con X-Road, con
consola web de pruebas. Sigue el patrón de `ejemplo-service-xroaf`
(inscripciones) y `estadisticas-cliente`: Spring Boot 3.3.5 / Java 17,
JAR ejecutable, consola en `/`, `GET /api/config`, cabecera
`X-Upstream-Url`, modo X-Road y TLS.

La versión **0.1.0** es la base previa al OpenAPI: incluye health e
invocador genérico para probar operaciones. Cuando la documentación OpenAPI
y la lógica de integración estén cerradas, el invocador genérico se
sustituye por endpoints espejo tipados y DTOs del servicio de perfil.

## Operaciones de la base 0.1.0

| Método | Ruta local | Qué hace |
| --- | --- | --- |
| GET | `/api/config` | Configuración efectiva (sin contraseñas) |
| GET | `/api/health` | Health del servicio destino (`perfil.api.endpoints.health`) |
| POST | `/api/invoke` | Invoca `{method, path, body}` en el destino y propaga estado/cuerpo |
| GET | `/` | Consola web de pruebas |

La URL destino se puede fijar por petición con la cabecera `X-Target-Api`
(la que usa la consola) o el parámetro `?target=`. Prioridad: cabecera >
parámetro > archivo de configuración. Cada respuesta lleva
`X-Upstream-Url` con la URL real llamada.

## Despliegue con JAR y archivo de configuración

Requiere Java 17 o superior. La configuración ya **no** se pasa como lista
de variables en el comando java: se toma del archivo externo
**`perfil-service.yml`** junto al JAR (o en `./config/perfil-service.yml`).

```bash
java -jar perfil-service-0.1.0.jar
```

Abre `http://localhost:8080`. Edita `perfil-service.yml` para cambiar
puerto, URL destino, rutas, modo X-Road y TLS sin recompilar. Un parámetro
del comando java todavía puede sobrescribir un valor puntual, pero el
despliegue normal es solo el JAR + el archivo.

Archivos incluidos:

- `perfil-service.yml` — configuración directa por defecto.
- `perfil-service-xroad-http.example.yml` — X-Road por HTTP (laboratorio).
- `perfil-service-xroad-https.example.yml` — X-Road por HTTPS con mTLS.

## Configuración (`perfil-service.yml`)

```yaml
server:
  port: 8080
  address: 0.0.0.0

perfil:
  api:
    base-url: http://localhost:8081
    connect-timeout: 5s
    read-timeout: 15s
    endpoints:
      health: /api/health
      perfil: /api/perfil
    x-road:
      enabled: false
      client: ""
      user-id: ""
    tls:
      auto-accept-certificates: false
      trust-store: ""
      trust-store-password: ""
      trust-store-type: PKCS12
      key-store: ""
      key-store-password: ""
      key-store-type: PKCS12
```

| Clave | Defecto | Qué hace |
| --- | --- | --- |
| `server.port` | `8080` | Puerto del servicio y de la consola |
| `server.address` | `0.0.0.0` | Interfaces de escucha (`127.0.0.1` = solo local) |
| `perfil.api.base-url` | `http://localhost:8081` | URL base del destino; en X-Road, URL `/r1/...` del SS consumidor |
| `perfil.api.connect-timeout` | `5s` | Tiempo para abrir la conexión |
| `perfil.api.read-timeout` | `15s` | Tiempo de espera de la respuesta |
| `perfil.api.endpoints.health` | `/api/health` | Ruta de estado del destino |
| `perfil.api.endpoints.perfil` | `/api/perfil` | Ruta base de perfil usada por la consola |
| `perfil.api.x-road.enabled` | `false` | Activa cabeceras X-Road |
| `perfil.api.x-road.client` | *(vacío)* | `X-Road-Client`: instancia/clase/código[/subsistema] |
| `perfil.api.x-road.user-id` | *(vacío)* | `X-Road-UserId` por defecto (operador) |
| `perfil.api.tls.auto-accept-certificates` | `false` | Acepta el certificado del servidor sin validar (laboratorio) |
| `perfil.api.tls.trust-store` / `-password` / `-type` | vacío / vacío / `PKCS12` | CA que valida al servidor |
| `perfil.api.tls.key-store` / `-password` / `-type` | vacío / vacío / `PKCS12` | Certificado cliente (mTLS) |

## Modo X-Road

Con `perfil.api.x-road.enabled: true`, cada llamada lleva `X-Road-Client`,
`X-Road-Id` (UUID por petición) y `X-Road-UserId` si hay usuario. El
cliente es obligatorio y se valida al arrancar. El `X-Road-UserId` sale del
operador que inicia la acción: la cabecera entrante manda; si no viene, se
usa el del archivo; si tampoco hay, no se envía.

Las respuestas devuelven el `X-Road-Id` usado y las cabeceras del SS
(`X-Road-Service`, `X-Road-Request-Hash`, `X-Road-Request-Id`,
`X-Road-Error`), también en errores.

## Errores

- Errores HTTP del destino (4xx/5xx): se propagan con el mismo estado y cuerpo.
- Sin conexión, TLS fallido o respuesta ilegible: `502` con la URL destino.
- URL, método o ruta no válidos: `400`.

## Compilación

```bash
./gradlew bootJar
```

El JAR queda en `build/libs/perfil-service-<version>.jar`. La versión vive
en `build.gradle` y se ve en la consola, en `GET /api/config`, en el log de
arranque y en el manifiesto. Historial en [`CHANGELOG.md`](CHANGELOG.md).

> Nota: `gradle/wrapper/gradle-wrapper.jar` no va en el repositorio por ser
> binario; va incluido en el zip de entrega. Al clonar, cópialo del zip o
> genera el wrapper con `gradle wrapper`.

## Pendiente: OpenAPI y lógica de perfil

Al recibir la documentación OpenAPI y la lógica a integrar se añadirán los
endpoints espejo tipados de perfil (rutas configurables en
`perfil.api.endpoints.*`), DTOs, formulario de consola con datos de ejemplo
y pruebas contra API simulada, subiendo la versión a 1.0.0.
