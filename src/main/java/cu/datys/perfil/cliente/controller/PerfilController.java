package cu.datys.perfil.cliente.controller;

import cu.datys.perfil.cliente.client.PerfilApiClient;
import cu.datys.perfil.cliente.client.RespuestaApi;
import cu.datys.perfil.cliente.dto.ConfiguracionRespuesta;
import cu.datys.perfil.cliente.dto.InvokeRequest;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Endpoints locales de perfil-service.
 *
 * <p>Base 0.1.0: configuración efectiva, health del destino e invocador
 * genérico para probar operaciones de perfil por X-Road mientras se cierra
 * el OpenAPI. Cada respuesta lleva {@code X-Upstream-Url} con la URL real
 * llamada y, en modo X-Road, el {@code X-Road-Id} usado más las cabeceras
 * que devuelva el Security Server.
 */
@RestController
@RequestMapping("/api")
public class PerfilController {

    public static final String TARGET_HEADER = "X-Target-Api";
    public static final String UPSTREAM_HEADER = "X-Upstream-Url";
    public static final String UPSTREAM_URL_ATTRIBUTE = "upstreamUrl";
    public static final String XROAD_ID_ATTRIBUTE = "xRoadId";

    public static final List<String> XROAD_RESPONSE_HEADERS = List.of(
            PerfilApiClient.XROAD_SERVICE_HEADER,
            PerfilApiClient.XROAD_REQUEST_HASH_HEADER,
            PerfilApiClient.XROAD_REQUEST_ID_HEADER,
            PerfilApiClient.XROAD_ERROR_HEADER);

    private final PerfilApiClient client;

    public PerfilController(PerfilApiClient client) {
        this.client = client;
    }

    @GetMapping("/config")
    public ConfiguracionRespuesta config() {
        return client.configuracion();
    }

    @GetMapping("/health")
    public ResponseEntity<String> health(
            @RequestHeader(value = TARGET_HEADER, required = false) String targetHeader,
            @RequestHeader(value = PerfilApiClient.XROAD_USER_ID_HEADER, required = false) String userIdHeader,
            @RequestParam(value = "target", required = false) String targetParam,
            HttpServletRequest httpRequest) {
        String target = target(targetHeader, targetParam);
        String url = client.urlHealth(target);
        String xRoadId = preparar(httpRequest, url);
        RespuestaApi<String> respuesta =
                client.health(target, client.resolverUserId(userIdHeader), xRoadId);
        return respuesta(respuesta, url, xRoadId);
    }

    @PostMapping("/invoke")
    public ResponseEntity<String> invoke(
            @RequestHeader(value = TARGET_HEADER, required = false) String targetHeader,
            @RequestHeader(value = PerfilApiClient.XROAD_USER_ID_HEADER, required = false) String userIdHeader,
            @RequestParam(value = "target", required = false) String targetParam,
            @RequestBody InvokeRequest request,
            HttpServletRequest httpRequest) {
        String target = target(targetHeader, targetParam);
        String url = client.urlPara(request.path(), target);
        String xRoadId = preparar(httpRequest, url);
        String body = request.body() == null ? null : request.body().toString();
        RespuestaApi<String> respuesta = client.invoke(request.method(), request.path(), body,
                target, client.resolverUserId(userIdHeader), xRoadId);
        return respuesta(respuesta, url, xRoadId);
    }

    private String preparar(HttpServletRequest httpRequest, String url) {
        httpRequest.setAttribute(UPSTREAM_URL_ATTRIBUTE, url);
        String xRoadId = client.nuevoIdXRoad();
        if (xRoadId != null) {
            httpRequest.setAttribute(XROAD_ID_ATTRIBUTE, xRoadId);
        }
        return xRoadId;
    }

    private ResponseEntity<String> respuesta(RespuestaApi<String> respuesta, String url, String xRoadId) {
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(respuesta.status());
        if (url != null) {
            builder.header(UPSTREAM_HEADER, url);
        }
        String idRespuesta = null;
        for (String nombre : XROAD_RESPONSE_HEADERS) {
            String valor = respuesta.cabecera(nombre);
            if (valor != null) {
                builder.header(nombre, valor);
            }
        }
        idRespuesta = respuesta.cabecera(PerfilApiClient.XROAD_ID_HEADER);
        String idFinal = idRespuesta != null ? idRespuesta : xRoadId;
        if (idFinal != null) {
            builder.header(PerfilApiClient.XROAD_ID_HEADER, idFinal);
        }
        String contentType = respuesta.cabecera("Content-Type");
        builder.contentType(contentType != null && contentType.contains("json")
                ? MediaType.APPLICATION_JSON : MediaType.TEXT_PLAIN);
        return builder.body(respuesta.cuerpo());
    }

    private String target(String targetHeader, String targetParam) {
        if (targetHeader != null && !targetHeader.isBlank()) {
            return targetHeader;
        }
        return targetParam;
    }
}
