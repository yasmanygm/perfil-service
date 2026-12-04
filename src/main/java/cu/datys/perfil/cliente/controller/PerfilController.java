package cu.datys.perfil.cliente.controller;

import cu.datys.perfil.cliente.client.DeudasClient;
import cu.datys.perfil.cliente.client.Destinos;
import cu.datys.perfil.cliente.client.NucleosClient;
import cu.datys.perfil.cliente.client.PersonasClient;
import cu.datys.perfil.cliente.client.RespuestaApi;
import cu.datys.perfil.cliente.client.ServicioDestino;
import cu.datys.perfil.cliente.client.ServicioHttpClient;
import cu.datys.perfil.cliente.dto.ConfiguracionRespuesta;
import cu.datys.perfil.cliente.dto.InvokeRequest;
import cu.datys.perfil.cliente.dto.NacidoRequest;
import cu.datys.perfil.cliente.dto.NotificacionNacimientoRequest;
import cu.datys.perfil.cliente.dto.PerfilRespuesta;
import cu.datys.perfil.cliente.service.PerfilService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Endpoints locales de perfil-service.
 *
 * <p>Principal: {@code GET /api/perfil/{ci}} integra persona + núcleo
 * (por nucleoId) + deudas (por CI). Además espeja las operaciones de los
 * tres servicios para probarlas desde la consola. Cada respuesta lleva
 * {@code X-Upstream-Url} con la URL real llamada y, en modo X-Road, el
 * {@code X-Road-Id} usado más las cabeceras que devuelva el SS.
 */
@RestController
@RequestMapping("/api")
public class PerfilController {

    public static final String TARGET_PERSONAS_HEADER = "X-Target-Personas";
    public static final String TARGET_NUCLEOS_HEADER = "X-Target-Nucleos";
    public static final String TARGET_DEUDAS_HEADER = "X-Target-Deudas";
    public static final String UPSTREAM_HEADER = "X-Upstream-Url";
    public static final String UPSTREAM_URL_ATTRIBUTE = "upstreamUrl";
    public static final String XROAD_ID_ATTRIBUTE = "xRoadId";

    public static final List<String> XROAD_RESPONSE_HEADERS = List.of(
            ServicioHttpClient.XROAD_SERVICE_HEADER,
            ServicioHttpClient.XROAD_REQUEST_HASH_HEADER,
            ServicioHttpClient.XROAD_REQUEST_ID_HEADER,
            ServicioHttpClient.XROAD_ERROR_HEADER);

    private final ServicioHttpClient http;
    private final PersonasClient personas;
    private final NucleosClient nucleos;
    private final DeudasClient deudas;
    private final PerfilService perfilService;

    public PerfilController(ServicioHttpClient http, PersonasClient personas, NucleosClient nucleos,
                            DeudasClient deudas, PerfilService perfilService) {
        this.http = http;
        this.personas = personas;
        this.nucleos = nucleos;
        this.deudas = deudas;
        this.perfilService = perfilService;
    }

    @GetMapping("/config")
    public ConfiguracionRespuesta config() {
        return perfilService.configuracion();
    }

    /** Perfil integrado: persona + núcleo (nucleoId) + deudas (CI). */
    @GetMapping("/perfil/{ci}")
    public ResponseEntity<?> perfil(
            @PathVariable String ci,
            @RequestParam(value = "impuestos", defaultValue = "false") boolean incluirImpuestos,
            @RequestHeader(value = TARGET_PERSONAS_HEADER, required = false) String targetPersonas,
            @RequestHeader(value = TARGET_NUCLEOS_HEADER, required = false) String targetNucleos,
            @RequestHeader(value = TARGET_DEUDAS_HEADER, required = false) String targetDeudas,
            @RequestHeader(value = ServicioHttpClient.XROAD_USER_ID_HEADER, required = false) String userIdHeader,
            @RequestParam(value = "targetPersonas", required = false) String targetPersonasParam,
            @RequestParam(value = "targetNucleos", required = false) String targetNucleosParam,
            @RequestParam(value = "targetDeudas", required = false) String targetDeudasParam,
            HttpServletRequest httpRequest) {
        Destinos destinos = destinos(targetPersonas, targetPersonasParam,
                targetNucleos, targetNucleosParam, targetDeudas, targetDeudasParam);
        String urlPersona = personas.urlObtener(ci, destinos);
        String xRoadId = preparar(httpRequest, urlPersona);
        PerfilService.ResultadoPerfil resultado = perfilService.consultarPerfil(
                ci, incluirImpuestos, destinos, http.resolverUserId(userIdHeader), xRoadId);
        if (resultado.esError()) {
            return respuesta(resultado.errorPersonas(), urlPersona, xRoadId);
        }
        PerfilRespuesta perfil = resultado.perfil();
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .header(UPSTREAM_HEADER, urlPersona)
                .contentType(MediaType.APPLICATION_JSON);
        agregarCabeceraFuente(builder, perfil, "nucleos", "X-Upstream-Nucleos-Url");
        agregarCabeceraFuente(builder, perfil, "deudas", "X-Upstream-Deudas-Url");
        if (xRoadId != null) {
            builder.header(ServicioHttpClient.XROAD_ID_HEADER, xRoadId);
        }
        return builder.body(perfil);
    }

    @GetMapping("/perfil/stats")
    public ResponseEntity<Map<String, Object>> perfilStats(
            @RequestHeader(value = TARGET_PERSONAS_HEADER, required = false) String targetPersonas,
            @RequestHeader(value = TARGET_NUCLEOS_HEADER, required = false) String targetNucleos,
            @RequestHeader(value = ServicioHttpClient.XROAD_USER_ID_HEADER, required = false) String userIdHeader,
            HttpServletRequest httpRequest) {
        Destinos destinos = destinos(targetPersonas, null, targetNucleos, null, null, null);
        String xRoadId = preparar(httpRequest, personas.urlStats(destinos));
        Map<String, Object> stats = perfilService.stats(destinos, http.resolverUserId(userIdHeader), xRoadId);
        return conXRoad(ResponseEntity.ok(), xRoadId).body(stats);
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health(
            @RequestHeader(value = TARGET_PERSONAS_HEADER, required = false) String targetPersonas,
            @RequestHeader(value = TARGET_NUCLEOS_HEADER, required = false) String targetNucleos,
            @RequestHeader(value = TARGET_DEUDAS_HEADER, required = false) String targetDeudas,
            @RequestHeader(value = ServicioHttpClient.XROAD_USER_ID_HEADER, required = false) String userIdHeader,
            HttpServletRequest httpRequest) {
        Destinos destinos = destinos(targetPersonas, null, targetNucleos, null, targetDeudas, null);
        String xRoadId = preparar(httpRequest, personas.urlHealth(destinos));
        Map<String, Object> salud = perfilService.salud(destinos, http.resolverUserId(userIdHeader), xRoadId);
        return conXRoad(ResponseEntity.ok(), xRoadId).body(salud);
    }

    // --- Espejo personas ---

    @GetMapping("/personas/{ci}")
    public ResponseEntity<String> obtenerPersona(
            @PathVariable String ci,
            @RequestHeader(value = TARGET_PERSONAS_HEADER, required = false) String target,
            @RequestHeader(value = ServicioHttpClient.XROAD_USER_ID_HEADER, required = false) String userIdHeader,
            @RequestParam(value = "target", required = false) String targetParam,
            HttpServletRequest httpRequest) {
        Destinos destinos = destinos(target, targetParam, null, null, null, null);
        String url = personas.urlObtener(ci, destinos);
        String xRoadId = preparar(httpRequest, url);
        return respuesta(personas.obtener(ci, destinos, http.resolverUserId(userIdHeader), xRoadId), url, xRoadId);
    }

    @GetMapping("/personas")
    public ResponseEntity<String> listarPersonas(
            @RequestHeader(value = TARGET_PERSONAS_HEADER, required = false) String target,
            @RequestHeader(value = ServicioHttpClient.XROAD_USER_ID_HEADER, required = false) String userIdHeader,
            @RequestParam(value = "target", required = false) String targetParam,
            HttpServletRequest httpRequest) {
        Destinos destinos = destinos(target, targetParam, null, null, null, null);
        String url = personas.urlListar(destinos);
        String xRoadId = preparar(httpRequest, url);
        return respuesta(personas.listar(destinos, http.resolverUserId(userIdHeader), xRoadId), url, xRoadId);
    }

    @PostMapping("/personas/{ciPadre}/nacido")
    public ResponseEntity<String> registrarNacido(
            @PathVariable String ciPadre,
            @RequestBody NacidoRequest nacido,
            @RequestHeader(value = TARGET_PERSONAS_HEADER, required = false) String target,
            @RequestHeader(value = ServicioHttpClient.XROAD_USER_ID_HEADER, required = false) String userIdHeader,
            @RequestParam(value = "target", required = false) String targetParam,
            HttpServletRequest httpRequest) {
        Destinos destinos = destinos(target, targetParam, null, null, null, null);
        String url = personas.urlRegistrarNacido(ciPadre, destinos);
        String xRoadId = preparar(httpRequest, url);
        return respuesta(personas.registrarNacido(ciPadre, nacido, destinos,
                http.resolverUserId(userIdHeader), xRoadId), url, xRoadId);
    }

    @GetMapping("/personas/stats")
    public ResponseEntity<String> statsPersonas(
            @RequestHeader(value = TARGET_PERSONAS_HEADER, required = false) String target,
            @RequestHeader(value = ServicioHttpClient.XROAD_USER_ID_HEADER, required = false) String userIdHeader,
            @RequestParam(value = "target", required = false) String targetParam,
            HttpServletRequest httpRequest) {
        Destinos destinos = destinos(target, targetParam, null, null, null, null);
        String url = personas.urlStats(destinos);
        String xRoadId = preparar(httpRequest, url);
        return respuesta(personas.stats(destinos, http.resolverUserId(userIdHeader), xRoadId), url, xRoadId);
    }

    // --- Espejo núcleos ---

    @GetMapping("/nucleos/{nucleoId}")
    public ResponseEntity<String> buscarNucleo(
            @PathVariable String nucleoId,
            @RequestHeader(value = TARGET_NUCLEOS_HEADER, required = false) String target,
            @RequestHeader(value = ServicioHttpClient.XROAD_USER_ID_HEADER, required = false) String userIdHeader,
            @RequestParam(value = "target", required = false) String targetParam,
            HttpServletRequest httpRequest) {
        Destinos destinos = destinos(null, null, target, targetParam, null, null);
        String url = nucleos.urlBuscar(nucleoId, destinos);
        String xRoadId = preparar(httpRequest, url);
        return respuesta(nucleos.buscar(nucleoId, destinos, http.resolverUserId(userIdHeader), xRoadId), url, xRoadId);
    }

    @GetMapping("/nucleos")
    public ResponseEntity<String> listarNucleos(
            @RequestHeader(value = TARGET_NUCLEOS_HEADER, required = false) String target,
            @RequestHeader(value = ServicioHttpClient.XROAD_USER_ID_HEADER, required = false) String userIdHeader,
            @RequestParam(value = "target", required = false) String targetParam,
            HttpServletRequest httpRequest) {
        Destinos destinos = destinos(null, null, target, targetParam, null, null);
        String url = nucleos.urlListar(destinos);
        String xRoadId = preparar(httpRequest, url);
        return respuesta(nucleos.listar(destinos, http.resolverUserId(userIdHeader), xRoadId), url, xRoadId);
    }

    @PostMapping("/nucleos/nacimiento")
    public ResponseEntity<String> notificarNacimiento(
            @RequestBody NotificacionNacimientoRequest notificacion,
            @RequestHeader(value = TARGET_NUCLEOS_HEADER, required = false) String target,
            @RequestHeader(value = ServicioHttpClient.XROAD_USER_ID_HEADER, required = false) String userIdHeader,
            @RequestParam(value = "target", required = false) String targetParam,
            HttpServletRequest httpRequest) {
        Destinos destinos = destinos(null, null, target, targetParam, null, null);
        String url = nucleos.urlNotificar(destinos);
        String xRoadId = preparar(httpRequest, url);
        return respuesta(nucleos.notificarNacimiento(notificacion, destinos,
                http.resolverUserId(userIdHeader), xRoadId), url, xRoadId);
    }

    @GetMapping("/nucleos/stats")
    public ResponseEntity<String> statsNucleos(
            @RequestHeader(value = TARGET_NUCLEOS_HEADER, required = false) String target,
            @RequestHeader(value = ServicioHttpClient.XROAD_USER_ID_HEADER, required = false) String userIdHeader,
            @RequestParam(value = "target", required = false) String targetParam,
            HttpServletRequest httpRequest) {
        Destinos destinos = destinos(null, null, target, targetParam, null, null);
        String url = nucleos.urlStats(destinos);
        String xRoadId = preparar(httpRequest, url);
        return respuesta(nucleos.stats(destinos, http.resolverUserId(userIdHeader), xRoadId), url, xRoadId);
    }

    // --- Espejo deudas ---

    @GetMapping("/deudas/{carnetIdentidad}")
    public ResponseEntity<String> consultarDeudas(
            @PathVariable String carnetIdentidad,
            @RequestHeader(value = TARGET_DEUDAS_HEADER, required = false) String target,
            @RequestHeader(value = ServicioHttpClient.XROAD_USER_ID_HEADER, required = false) String userIdHeader,
            @RequestParam(value = "target", required = false) String targetParam,
            HttpServletRequest httpRequest) {
        Destinos destinos = destinos(null, null, null, null, target, targetParam);
        String url = deudas.urlConsultar(carnetIdentidad, destinos);
        String xRoadId = preparar(httpRequest, url);
        return respuesta(deudas.consultar(carnetIdentidad, destinos,
                http.resolverUserId(userIdHeader), xRoadId), url, xRoadId);
    }

    @GetMapping("/impuestos")
    public ResponseEntity<String> impuestos(
            @RequestHeader(value = TARGET_DEUDAS_HEADER, required = false) String target,
            @RequestHeader(value = ServicioHttpClient.XROAD_USER_ID_HEADER, required = false) String userIdHeader,
            @RequestParam(value = "target", required = false) String targetParam,
            HttpServletRequest httpRequest) {
        Destinos destinos = destinos(null, null, null, null, target, targetParam);
        String url = deudas.urlImpuestos(destinos);
        String xRoadId = preparar(httpRequest, url);
        return respuesta(deudas.impuestos(destinos, http.resolverUserId(userIdHeader), xRoadId), url, xRoadId);
    }

    // --- Invocador genérico de diagnóstico ---

    @PostMapping("/invoke")
    public ResponseEntity<String> invoke(
            @RequestHeader(value = TARGET_PERSONAS_HEADER, required = false) String targetPersonas,
            @RequestHeader(value = TARGET_NUCLEOS_HEADER, required = false) String targetNucleos,
            @RequestHeader(value = TARGET_DEUDAS_HEADER, required = false) String targetDeudas,
            @RequestHeader(value = ServicioHttpClient.XROAD_USER_ID_HEADER, required = false) String userIdHeader,
            @RequestBody InvokeRequest request,
            HttpServletRequest httpRequest) {
        Destinos destinos = destinos(targetPersonas, null, targetNucleos, null, targetDeudas, null);
        ServicioDestino servicio = ServicioDestino.desde(request.servicio());
        String url = http.urlPara(servicio, request.path(), destinos);
        String xRoadId = preparar(httpRequest, url);
        String body = request.body() == null ? null : request.body().toString();
        RespuestaApi<String> respuesta = http.invoke(servicio, request.method(), request.path(), body,
                destinos, http.resolverUserId(userIdHeader), xRoadId);
        return respuesta(respuesta, url, xRoadId);
    }

    private Destinos destinos(String personasHeader, String personasParam,
                              String nucleosHeader, String nucleosParam,
                              String deudasHeader, String deudasParam) {
        return new Destinos(
                primero(personasHeader, personasParam),
                primero(nucleosHeader, nucleosParam),
                primero(deudasHeader, deudasParam));
    }

    private String primero(String cabecera, String parametro) {
        if (cabecera != null && !cabecera.isBlank()) {
            return cabecera;
        }
        return parametro;
    }

    private String preparar(HttpServletRequest httpRequest, String url) {
        httpRequest.setAttribute(UPSTREAM_URL_ATTRIBUTE, url);
        String xRoadId = http.nuevoIdXRoad();
        if (xRoadId != null) {
            httpRequest.setAttribute(XROAD_ID_ATTRIBUTE, xRoadId);
        }
        return xRoadId;
    }

    private ResponseEntity.BodyBuilder conXRoad(ResponseEntity.BodyBuilder builder, String xRoadId) {
        if (xRoadId != null) {
            builder.header(ServicioHttpClient.XROAD_ID_HEADER, xRoadId);
        }
        return builder;
    }

    private void agregarCabeceraFuente(ResponseEntity.BodyBuilder builder, PerfilRespuesta perfil,
                                       String fuente, String cabecera) {
        PerfilRespuesta.Fuente detalle = perfil.fuentes().get(fuente);
        if (detalle != null && detalle.url() != null) {
            builder.header(cabecera, detalle.url());
        }
    }

    private ResponseEntity<String> respuesta(RespuestaApi<String> respuesta, String url, String xRoadId) {
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(respuesta.status());
        if (url != null) {
            builder.header(UPSTREAM_HEADER, url);
        }
        for (String nombre : XROAD_RESPONSE_HEADERS) {
            String valor = respuesta.cabecera(nombre);
            if (valor != null) {
                builder.header(nombre, valor);
            }
        }
        String idRespuesta = respuesta.cabecera(ServicioHttpClient.XROAD_ID_HEADER);
        String idFinal = idRespuesta != null ? idRespuesta : xRoadId;
        if (idFinal != null) {
            builder.header(ServicioHttpClient.XROAD_ID_HEADER, idFinal);
        }
        String contentType = respuesta.cabecera("Content-Type");
        builder.contentType(contentType != null && contentType.contains("json")
                ? MediaType.APPLICATION_JSON : MediaType.TEXT_PLAIN);
        return builder.body(respuesta.cuerpo());
    }
}
