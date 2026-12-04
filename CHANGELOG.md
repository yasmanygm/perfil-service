# Changelog

## 1.2.0 — 2026-12-04

- Consola web: nueva opción «Ver diagrama» que muestra el diagrama
  funcional del ejemplo implementado, con los nombres de los endpoints y
  los Security Servers de X-Road delante de cada servicio (SS consumidor
  GD, SS proveedor de Identidad para personas/núcleos y SS proveedor del
  BCC para deudas), la composición del perfil y la tabla de endpoints con
  su función. El diagrama se puede ocultar con el mismo botón.
- Despliegue: `java -jar perfil-service-1.2.0.jar`.

## 1.1.0 — 2026-12-04

La integración queda reducida a los tres endpoints que usa el perfil; los
demás endpoints documentados en los OpenAPI dejan de usarse. La integración
con X-Road se mantiene completa (cliente validado, cabeceras, TLS/mTLS y
ejemplos HTTP/HTTPS).

- Solo se usan `GET /api/personas/{ci}`, `GET /api/nucleos/{nucleoId}` y
  `GET /api/deudas/{carnetIdentidad}`. Retirados: espejos de personas,
  núcleos y deudas, listados, registro de nacidos, notificación de
  nacimiento, catálogo de impuestos (`?impuestos=true` incluido), stats y
  salud agregadas e invocador genérico.
- Endpoints locales resultantes: `GET /api/perfil/{ci}`, `GET /api/config`
  y `GET /api/health` (salud local, sin llamar a los destinos).
- Configuración simplificada: cada servicio declara solo su endpoint
  (`obtener`, `buscar`, `consultar`) en `perfil-service.yml` y en los
  ejemplos X-Road.
- Corrección: `resumen.registrosDeuda` ahora es 0 sin deuda y 1 con deuda
  (antes contaba los campos del objeto de respuesta).
- Consola web renovada: diseño moderno con tarjetas de persona/núcleo/
  deudas, fuentes con estado, visor JSON con copiar/descargar, destinos y
  X-Road-UserId editables, panel de configuración y el listado temporal de
  perfiles adicionados (sin persistencia).
- Despliegue: `java -jar perfil-service-1.1.0.jar`.

## 1.0.0 — 2026-12-04

Primera versión con la lógica de integración del perfil, desde la
documentación OpenAPI de personas, núcleos y deudas (en `openapi/`).

- Web de consulta de perfil: `GET /api/perfil/{ci}` integra la persona
  (personas, 8083), su núcleo con el `nucleoId` (núcleos, 8085) y sus
  deudas con el CI (deudas, 7000). Respuesta con `persona`, `nucleo`,
  `deudas`, `resumen`, `fuentes` y `avisos`; si núcleos o deudas fallan, el
  perfil se devuelve parcial. `?impuestos=true` añade el catálogo de
  impuestos.
- Consola web: consulta por CI con tarjetas de persona/núcleo/deudas,
  destinos editables por servicio, listados rápidos (personas con
  «Consultar» y «Consultar y adicionar»), impuestos, stats y health.
- **Listado temporal de perfiles adicionados** en una tabla inferior de la
  consola: «Adicionar a la lista» añade el perfil consultado, con «Ver»,
  «Quitar» y «Vaciar lista». Sin persistencia: vive solo en la página y al
  refrescar se pierde (solo para pruebas).
- Espejos de los tres servicios: personas (obtener, listar, registrar
  nacido, stats), núcleos (buscar, listar, notificar nacimiento, stats) y
  deudas (consultar, impuestos), más salud y stats agregadas e invocador
  genérico de diagnóstico por servicio.
- Configuración por archivo externo `perfil-service.yml` junto al JAR: tres
  servicios con su `base-url` y rutas configurables, timeouts, X-Road y
  TLS. Despliegue: `java -jar perfil-service-1.0.0.jar`.
- Destinos por petición con `X-Target-Personas`, `X-Target-Nucleos` y
  `X-Target-Deudas`; cabeceras `X-Upstream-Url` (y por fuente en el
  perfil) con las URL reales llamadas.
- Modo X-Road y TLS equivalentes a los servicios anteriores: cliente
  validado al arrancar, `X-Road-Id` por petición, `X-Road-UserId`
  (cabecera > archivo > omitir), cabeceras del SS devueltas, truststore /
  keystore PKCS12 y autoaceptar solo para laboratorio.
- Errores: personas propaga su estado y cuerpo; núcleos/deudas con fallo
  dan perfil parcial con avisos; sin conexión, 502; petición inválida, 400.

## 0.1.0 — 2026-12-04

Base inicial previa al OpenAPI: consola, `GET /api/config`, health e
invocador genérico, con configuración por `perfil-service.yml`.
