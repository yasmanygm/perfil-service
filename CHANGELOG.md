# Changelog

## 0.1.0 — 2026-12-04

Base inicial de perfil-service, previa al OpenAPI definitivo.

- App web Spring Boot 3.3.5 / Java 17 con consola en `/`, `GET /api/config`,
  `GET /api/health` y `POST /api/invoke` genérico para probar operaciones
  del servicio de perfil destino.
- Configuración de despliegue por archivo externo `perfil-service.yml`
  junto al JAR (o `./config/perfil-service.yml`): puerto, dirección, URL
  base, timeouts, rutas health/perfil, modo X-Road y TLS. El comando de
  despliegue queda en `java -jar perfil-service-0.1.0.jar`.
- URL destino por petición con `X-Target-Api` o `?target=`; cada respuesta
  lleva `X-Upstream-Url` con la URL real llamada.
- Modo X-Road: cliente validado al arrancar, `X-Road-Id` por petición,
  `X-Road-UserId` (cabecera entrante > archivo > omitir) y cabeceras del
  Security Server devueltas a la consola, también en errores.
- TLS con HttpClient del JDK: truststore, keystore cliente (mTLS) y
  autoaceptar certificados solo para laboratorio. Las contraseñas nunca se
  muestran en la consola ni en `/api/config`.
- Errores HTTP del destino propagados con estado y cuerpo; sin conexión o
  TLS fallido, 502; URL/método/ruta no válidos, 400.
- Pendiente: incorporar la documentación OpenAPI y la lógica de perfil
  como endpoints espejo tipados (versión 1.0.0).
