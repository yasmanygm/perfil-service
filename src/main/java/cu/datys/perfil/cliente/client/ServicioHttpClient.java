package cu.datys.perfil.cliente.client;

import cu.datys.perfil.cliente.config.ApiProperties;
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
import java.util.Set;
import java.util.UUID;

/**
 * Transporte HTTP común hacia los tres servicios destino (personas, núcleos
 * y deudas), con cabeceras X-Road cuando el modo está activo.
 *
 * <p>Los errores HTTP del destino se propagan con su estado y cuerpo; los
 * fallos de conexión se convierten en {@link ApiNoDisponibleException}
 * (502). La URL base de cada servicio se resuelve así: destino fijado por
 * petición (consola) &gt; {@code perfil-service.yml}.
 */
@Service
public class ServicioHttpClient {

    private static final Logger log = LoggerFactory.getLogger(ServicioHttpClient.class);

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

    public ServicioHttpClient(RestClient.Builder builder, ApiProperties properties,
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
        log.info("Servicios destino: personas={}, nucleos={}, deudas={}",
                properties.servicios().personas().baseUrl(),
                properties.servicios().nucleos().baseUrl(),
                properties.servicios().deudas().baseUrl());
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

    /** Invoca una ruta relativa del servicio indicado conservando estado, cuerpo y cabeceras. */
    public RespuestaApi<String> invoke(ServicioDestino servicio, String method, String path, String body,
                                       Destinos destinos, String userId, String xRoadId) {
        String base = resolverBase(servicio, destinos);
        String ruta = normalizarRuta(path);
        HttpMethod metodo = metodo(method);
        logLlamada(servicio, metodo.name(), base + ruta, xRoadId);
        try {
            RestClient.RequestBodySpec spec = builder.baseUrl(base).build().method(metodo)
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
            return new RespuestaApi<>(e.getStatusCode().value(),
                    e.getResponseBodyAsString(), e.getResponseHeaders());
        } catch (ResourceAccessException | IllegalArgumentException e) {
            log.warn("Fallo de comunicación con {} en {}: {}", servicio.id(), base, e.toString());
            throw new ApiNoDisponibleException(servicio.id(), base, e);
        }
    }

    public String urlPara(ServicioDestino servicio, String path, Destinos destinos) {
        return resolverBase(servicio, destinos) + normalizarRuta(path);
    }

    public String resolverBase(ServicioDestino servicio, Destinos destinos) {
        String porPeticion = destinos == null ? null : destinos.para(servicio);
        String base = (porPeticion != null && !porPeticion.isBlank())
                ? porPeticion.trim()
                : baseConfigurada(servicio);
        URI uri;
        try {
            uri = URI.create(base);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("URL del servicio " + servicio.id() + " no válida: " + base);
        }
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                || uri.getHost() == null) {
            throw new IllegalArgumentException(
                    "URL del servicio " + servicio.id() + " no válida: " + base + " (debe ser http://host:puerto)");
        }
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base;
    }

    public String baseConfigurada(ServicioDestino servicio) {
        return switch (servicio) {
            case PERSONAS -> properties.servicios().personas().baseUrl();
            case NUCLEOS -> properties.servicios().nucleos().baseUrl();
            case DEUDAS -> properties.servicios().deudas().baseUrl();
        };
    }

    public ApiProperties properties() {
        return properties;
    }

    public String version() {
        return version;
    }

    public boolean xRoadActivo() {
        return xRoadActivo;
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

    private void logLlamada(ServicioDestino servicio, String metodo, String url, String xRoadId) {
        if (xRoadActivo && xRoadId != null) {
            log.info("[{}] {} {} [{}={}]", servicio.id(), metodo, url, XROAD_ID_HEADER, xRoadId);
        } else {
            log.info("[{}] {} {}", servicio.id(), metodo, url);
        }
    }

    private String normalizarRuta(String path) {
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("La ruta a invocar es obligatoria (p. ej. /api/personas)");
        }
        String ruta = path.trim();
        if (ruta.startsWith("http://") || ruta.startsWith("https://")) {
            throw new IllegalArgumentException(
                    "La ruta debe ser relativa a la base del servicio, no una URL completa: " + ruta);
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
        String delManifiesto = ServicioHttpClient.class.getPackage().getImplementationVersion();
        return delManifiesto != null ? delManifiesto : "dev";
    }
}
