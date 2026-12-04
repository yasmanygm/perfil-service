package cu.datys.perfil.cliente.client;

import cu.datys.perfil.cliente.config.ApiProperties;
import cu.datys.perfil.cliente.dto.ConfiguracionRespuesta;
import cu.datys.perfil.cliente.error.ApiNoDisponibleException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;

/**
 * Cliente HTTP del servicio de perfil destino.
 *
 * <p>En esta base 0.1.0 ofrece health y un invocador genérico
 * ({@code method + path + body}) para probar la integración X-Road antes de
 * cerrar el OpenAPI. Cuando la especificación esté definida, el invocador
 * se sustituye por métodos espejo tipados, como en los proyectos anteriores.
 *
 * <p>La URL destino se resuelve así: cabecera {@code X-Target-Api} de la
 * petición, parámetro {@code target} o {@code perfil.api.base-url}. En modo
 * X-Road cada llamada lleva {@code X-Road-Client}, {@code X-Road-Id} y
 * {@code X-Road-UserId} si hay usuario; los errores HTTP del destino se
 * propagan con su estado y cuerpo, y los fallos de conexión se convierten
 * en 502.
 */
@Service
public class PerfilApiClient {

    private static final Logger log = LoggerFactory.getLogger(PerfilApiClient.class);

    public static final String XROAD_CLIENT_HEADER = "X-Road-Client";
    public static final String XROAD_ID_HEADER = "X-Road-Id";
    public static final String XROAD_USER_ID_HEADER = "X-Road-UserId";
    public static final String XROAD_SERVICE_HEADER = "X-Road-Service";
    public static final String XROAD_REQUEST_HASH_HEADER = "X-Road-Request-Hash";
    public static final String XROAD_REQUEST_ID_HEADER = "X-Road-Request-Id";
    public static final String XROAD_ERROR_HEADER = "X-Road-Error";

    private static final Set<String> METODOS_CON_CUERPO = Set.of("POST", "PUT", "PATCH");

    private final RestClient.Builder builder;
    private final ApiProperties properties;
    private final String version;
    private final boolean xRoadActivo;
    private final String xRoadClient;
    private final String rutaHealth;
    private final String rutaPerfil;

    public PerfilApiClient(RestClient.Builder builder, ApiProperties properties,
                           ObjectProvider<BuildProperties> buildProperties) {
        this.builder = builder;
        this.properties = properties;
        this.version = resolverVersion(buildProperties);
        log.info("Versión del servicio: {}", version);
        this.xRoadActivo = properties.xRoad().enabled();
        this.xRoadClient = properties.xRoad().client();
        if (xRoadActivo) {
            log.info("Modo X-Road activo: {}={}", XROAD_CLIENT_HEADER, xRoadClient);
        } else {
            log.info("Modo directo (sin X-Road): las llamadas no llevan cabeceras X-Road");
        }
        this.rutaHealth = properties.endpoints().health();
        this.rutaPerfil = properties.endpoints().perfil();
        log.info("Endpoints del destino: health={}, perfil={}", rutaHealth, rutaPerfil);
    }

    public String nuevoIdXRoad() {
        return xRoadActivo ? UUID.randomUUID().toString() : null;
    }

    public String resolverUserId(String userIdEntrante) {
        if (!xRoadActivo) {
            return null;
        }
        if (userIdEntrante != null && !userIdEntrante.isBlank()) {
            return userIdEntrante.trim();
        }
        String porDefecto = properties.xRoad().userId();
        return porDefecto == null || porDefecto.isBlank() ? null : porDefecto;
    }

    /** GET health del servicio destino. */
    public RespuestaApi<String> health(String target, String userId, String xRoadId) {
        return invoke("GET", rutaHealth, null, target, userId, xRoadId);
    }

    /**
     * Invoca una operación del servicio destino conservando estado, cuerpo y
     * cabeceras de respuesta. {@code path} es relativo a la base destino
     * (en X-Road, relativo a la URL /r1/... del servicio).
     */
    public RespuestaApi<String> invoke(String method, String path, String body,
                                       String target, String userId, String xRoadId) {
        String base = resolverBase(target);
        String ruta = normalizarRuta(path);
        HttpMethod metodo = metodo(method);
        logLlamada(metodo.name(), base + ruta, xRoadId);
        try {
            RestClient.RequestBodySpec spec = cliente(base).method(metodo)
                    .uri(ruta)
                    .headers(h -> aplicarCabecerasXRoad(h, userId, xRoadId))
                    .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_PLAIN, MediaType.ALL);
            ResponseEntity<String> entidad;
            if (body != null && METODOS_CON_CUERPO.contains(metodo.name())) {
                entidad = spec.contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .toEntity(String.class);
            } else {
                entidad = spec.retrieve().toEntity(String.class);
            }
            return RespuestaApi.de(entidad);
        } catch (HttpStatusCodeException e) {
            // El destino respondió con error HTTP: se propaga tal cual.
            return new RespuestaApi<>(e.getStatusCode().value(),
                    e.getResponseBodyAsString(), e.getResponseHeaders());
        } catch (ResourceAccessException | IllegalArgumentException e) {
            throw noDisponible(base, e);
        }
    }

    public String urlHealth(String target) {
        return resolverBase(target) + rutaHealth;
    }

    public String urlPara(String path, String target) {
        return resolverBase(target) + normalizarRuta(path);
    }

    public ConfiguracionRespuesta configuracion() {
        ApiProperties.Tls tls = properties.tls();
        return new ConfiguracionRespuesta(
                version,
                properties.baseUrl(),
                new ConfiguracionRespuesta.Endpoints(rutaHealth, rutaPerfil, "POST /api/invoke"),
                formato(properties.connectTimeout()),
                formato(properties.readTimeout()),
                new ConfiguracionRespuesta.XRoad(xRoadActivo, xRoadClient,
                        properties.xRoad().userId()),
                new ConfiguracionRespuesta.Tls(tls.autoAcceptCertificates(),
                        tls.trustStore() != null, tls.trustStoreType(),
                        tls.keyStore() != null, tls.keyStoreType()));
    }

    public String version() {
        return version;
    }

    private void aplicarCabecerasXRoad(HttpHeaders headers, String userId, String xRoadId) {
        if (!xRoadActivo) {
            return;
        }
        headers.set(XROAD_CLIENT_HEADER, xRoadClient);
        headers.set(XROAD_ID_HEADER, xRoadId != null ? xRoadId : UUID.randomUUID().toString());
        String userIdEfectivo = resolverUserId(userId);
        if (userIdEfectivo != null) {
            headers.set(XROAD_USER_ID_HEADER, userIdEfectivo);
        }
    }

    private void logLlamada(String metodo, String url, String xRoadId) {
        if (xRoadActivo && xRoadId != null) {
            log.info("{} {} [{}={}]", metodo, url, XROAD_ID_HEADER, xRoadId);
        } else {
            log.info("{} {}", metodo, url);
        }
    }

    private RestClient cliente(String base) {
        return builder.baseUrl(base).build();
    }

    private ApiNoDisponibleException noDisponible(String base, RuntimeException e) {
        log.warn("Fallo de comunicación con el servicio destino en {}: {}", base, e.toString());
        return new ApiNoDisponibleException(base, e);
    }

    private String resolverBase(String target) {
        String base = (target != null && !target.isBlank()) ? target.trim() : properties.baseUrl();
        URI uri;
        try {
            uri = URI.create(base);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("URL del servicio destino no válida: " + base);
        }
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                || uri.getHost() == null) {
            throw new IllegalArgumentException(
                    "URL del servicio destino no válida: " + base + " (debe ser http://host:puerto)");
        }
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base;
    }

    private String normalizarRuta(String path) {
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("La ruta a invocar es obligatoria (p. ej. /api/perfil)");
        }
        String ruta = path.trim();
        if (ruta.startsWith("http://") || ruta.startsWith("https://")) {
            throw new IllegalArgumentException(
                    "La ruta debe ser relativa a la base destino, no una URL completa: " + ruta);
        }
        if (!ruta.startsWith("/")) {
            ruta = "/" + ruta;
        }
        return ruta;
    }

    private HttpMethod metodo(String method) {
        if (method == null || method.isBlank()) {
            return HttpMethod.GET;
        }
        try {
            return HttpMethod.valueOf(method.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Método HTTP no válido: " + method);
        }
    }

    private static String resolverVersion(ObjectProvider<BuildProperties> buildProperties) {
        BuildProperties info = buildProperties.getIfAvailable();
        if (info != null && info.getVersion() != null) {
            return info.getVersion();
        }
        String delManifiesto = PerfilApiClient.class.getPackage().getImplementationVersion();
        return delManifiesto != null ? delManifiesto : "dev";
    }

    private static String formato(Duration duracion) {
        long millis = duracion.toMillis();
        return millis % 1000 == 0 ? (millis / 1000) + "s" : millis + "ms";
    }
}
