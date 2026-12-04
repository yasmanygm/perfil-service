# perfil-service

Web de consulta de perfil con integración X-Road. Al consultar un CI, el
servicio integra tres servicios usando solo tres endpoints:

1. **Personas** (`http://172.24.36.4:8083`): obtiene la persona por CI
   (fuente principal; si no existe, se propaga su error).
2. **Núcleos** (`http://172.24.36.4:8085`): consulta el núcleo con el
   `nucleoId` que trae la persona.
3. **Deudas** (`http://172.24.36.4:7000`, producción
   `https://srv-bcc.gob.cu`): consulta las deudas con el CI.

Si núcleos o deudas fallan, el perfil se devuelve parcial con avisos y el
estado de cada fuente. Los demás endpoints documentados en los OpenAPI
(listados, stats, registro de nacidos, impuestos…) no se usan. La
documentación OpenAPI integrada está en [`openapi/`](openapi/):
`personas.json`, `nucleos.json` y `deudas.json`.

Spring Boot 3.3.5 / Java 17, JAR ejecutable, consola en `/`,
`GET /api/config`, cabeceras `X-Upstream-Url`, modo X-Road y TLS, como en
`ejemplo-service-xroaf` (inscripciones) y `estadisticas-cliente`.

## Consola web

En `/`: consola moderna con campo de CI para consultar el perfil integrado
(tarjetas de persona, núcleo y deudas con iconos, fuentes con estado,
avisos y visor JSON con copiar/descargar), destinos editables por servicio
y X-Road-UserId del operador, panel de configuración efectiva y botón de
health local.

**Diagrama funcional:** el botón «Ver diagrama» muestra el diagrama del
ejemplo implementado, con los nombres de los endpoints y los Security
Servers de X-Road delante de cada servicio (SS consumidor GD, SS
proveedor de Identidad para personas/núcleos y SS proveedor del BCC para
deudas), la composición del perfil y la tabla de endpoints con su
función. «Ocultar diagrama» lo repliega.

**Listado temporal de perfiles adicionados:** tras consultar un perfil,
«Adicionar a la lista» lo añade a una tabla inferior de la página (CI,
nombre, núcleo, miembros, dieta, deudas, provincia/municipio), con «Ver»,
«Quitar» y «Vaciar lista». Es solo para pruebas y **sin persistencia**:
vive en la memoria de la página; al refrescar, los datos adicionados se
pierden.

## Operaciones

| Método | Ruta local | Qué hace |
| --- | --- | --- |
| GET | `/api/perfil/{ci}` | **Perfil integrado**: persona + núcleo (nucleoId) + deudas (CI) |
| GET | `/api/health` | Salud local del servicio (no llama a los destinos) |
| GET | `/api/config` | Configuración efectiva (sin contraseñas) |

Endpoints de los servicios destino que se usan (uno por servicio):
`GET /api/personas/{ci}`, `GET /api/nucleos/{nucleoId}` y
`GET /api/deudas/{carnetIdentidad}`.

La respuesta del perfil incluye `persona`, `nucleo`, `deudas`, `resumen`
(nombre completo, miembros, dieta, estado de deudas), `fuentes` (estado y
URL real por servicio) y `avisos` cuando una integración no se pudo
completar. Las cabeceras `X-Upstream-Url`, `X-Upstream-Nucleos-Url` y
`X-Upstream-Deudas-Url` muestran las URL reales llamadas.

Los destinos se pueden fijar por petición sin reiniciar: cabeceras
`X-Target-Personas`, `X-Target-Nucleos` y `X-Target-Deudas` (las que usa la
consola) o parámetros `targetPersonas`, `targetNucleos`, `targetDeudas`.

## Despliegue con JAR y archivo de configuración

Requiere Java 17 o superior. La configuración se toma del archivo externo
**`perfil-service.yml`** junto al JAR (o en `./config/perfil-service.yml`):

```bash
java -jar perfil-service-1.2.0.jar
```

Abre `http://localhost:8080`. Edita `perfil-service.yml` para cambiar
puerto, URLs de los tres servicios, rutas, modo X-Road y TLS sin
recompilar.

Archivos incluidos:

- `perfil-service.yml` — configuración directa por defecto.
- `perfil-service-xroad-http.example.yml` — X-Road por HTTP (laboratorio).
- `perfil-service-xroad-https.example.yml` — X-Road por HTTPS con mTLS.

## Configuración (`perfil-service.yml`)

| Clave | Defecto | Qué hace |
| --- | --- | --- |
| `server.port` | `8080` | Puerto del servicio y de la consola |
| `server.address` | `0.0.0.0` | Interfaces de escucha (`127.0.0.1` = solo local) |
| `perfil.api.servicios.personas.base-url` | `http://172.24.36.4:8083` | Servicio de personas (en X-Road, su URL `/r1/...`) |
| `perfil.api.servicios.nucleos.base-url` | `http://172.24.36.4:8085` | Servicio de núcleos |
| `perfil.api.servicios.deudas.base-url` | `http://172.24.36.4:7000` | Servicio de deudas (producción: `https://srv-bcc.gob.cu`) |
| `perfil.api.servicios.*.endpoints.*` | rutas del OpenAPI | Ruta del endpoint usado por servicio (`obtener`, `buscar`, `consultar`; los `{ci}`, `{nucleoId}` etc. se sustituyen) |
| `perfil.api.connect-timeout` / `read-timeout` | `5s` / `15s` | Tiempos de espera |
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
usa el del archivo; si tampoco hay, no se envía. Las respuestas devuelven
el `X-Road-Id` usado y las cabeceras del SS (`X-Road-Service`,
`X-Road-Request-Hash`, `X-Road-Request-Id`, `X-Road-Error`), también en
errores.

## Errores

- Persona no encontrada u otro error HTTP de personas: se propaga con su
  estado y cuerpo.
- Núcleo o deudas con error/sin conexión: perfil parcial con `avisos` y el
  estado en `fuentes` (la consulta del perfil responde 200).
- Sin conexión o TLS fallido hacia personas: `502`; URL o parámetro no
  válidos: `400`.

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
