package cu.datys.perfil.cliente.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import cu.datys.perfil.cliente.client.DeudasClient;
import cu.datys.perfil.cliente.client.Destinos;
import cu.datys.perfil.cliente.client.NucleosClient;
import cu.datys.perfil.cliente.client.PersonasClient;
import cu.datys.perfil.cliente.client.RespuestaApi;
import cu.datys.perfil.cliente.client.ServicioDestino;
import cu.datys.perfil.cliente.client.ServicioHttpClient;
import cu.datys.perfil.cliente.config.ApiProperties;
import cu.datys.perfil.cliente.dto.ConfiguracionRespuesta;
import cu.datys.perfil.cliente.dto.ImpuestoDto;
import cu.datys.perfil.cliente.dto.NucleoDto;
import cu.datys.perfil.cliente.dto.PerfilRespuesta;
import cu.datys.perfil.cliente.dto.PersonaDto;
import cu.datys.perfil.cliente.error.ApiNoDisponibleException;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lógica de integración del perfil.
 *
 * <p>Consultar un perfil por CI: 1) persona en el servicio de personas
 * (fuente principal; su error se propaga), 2) núcleo con el
 * {@code nucleoId} de la persona, 3) deudas con el CI. Si núcleos o deudas
 * fallan, el perfil se devuelve parcial con avisos, para que la web muestre
 * lo que sí se pudo integrar.
 */
@Service
public class PerfilService {

    private final ServicioHttpClient http;
    private final PersonasClient personas;
    private final NucleosClient nucleos;
    private final DeudasClient deudas;
    private final ObjectMapper mapper;

    public PerfilService(ServicioHttpClient http, PersonasClient personas,
                         NucleosClient nucleos, DeudasClient deudas, ObjectMapper mapper) {
        this.http = http;
        this.personas = personas;
        this.nucleos = nucleos;
        this.deudas = deudas;
        this.mapper = mapper;
    }

    /** Resultado de consultar el perfil: o el perfil integrado o el error de personas a propagar. */
    public record ResultadoPerfil(PerfilRespuesta perfil, RespuestaApi<String> errorPersonas) {
        public boolean esError() {
            return errorPersonas != null;
        }
    }

    public ResultadoPerfil consultarPerfil(String ci, boolean incluirImpuestos,
                                           Destinos destinos, String userId, String xRoadId) {
        String ciLimpio = ci == null ? "" : ci.trim();
        if (ciLimpio.isBlank()) {
            throw new IllegalArgumentException("El CI es obligatorio para consultar el perfil");
        }
        RespuestaApi<String> respuestaPersona = personas.obtener(ciLimpio, destinos, userId, xRoadId);
        if (!respuestaPersona.esExitosa()) {
            return new ResultadoPerfil(null, respuestaPersona);
        }
        PersonaDto persona = leer(respuestaPersona.cuerpo(), PersonaDto.class, "personas");

        Map<String, PerfilRespuesta.Fuente> fuentes = new LinkedHashMap<>();
        List<String> avisos = new ArrayList<>();
        fuentes.put("personas", new PerfilRespuesta.Fuente("OK", respuestaPersona.status(),
                personas.urlObtener(ciLimpio, destinos), null));

        NucleoDto nucleo = integrarNucleo(persona, destinos, userId, xRoadId, fuentes, avisos);
        JsonNode deudasNode = integrarDeudas(ciLimpio, destinos, userId, xRoadId, fuentes, avisos);
        List<ImpuestoDto> impuestos = incluirImpuestos
                ? integrarImpuestos(destinos, userId, xRoadId, fuentes, avisos)
                : null;

        PerfilRespuesta.Resumen resumen = new PerfilRespuesta.Resumen(
                nombreCompleto(persona),
                persona.nucleoId(),
                nucleo != null,
                nucleo == null ? null : nucleo.miembros(),
                nucleo == null ? null : nucleo.dietaBase(),
                fuentes.get("deudas").estado(),
                contarRegistros(deudasNode));

        PerfilRespuesta perfil = new PerfilRespuesta(
                persona.ci() != null ? persona.ci() : ciLimpio,
                persona, nucleo, deudasNode, impuestos, resumen, fuentes, avisos);
        return new ResultadoPerfil(perfil, null);
    }

    private NucleoDto integrarNucleo(PersonaDto persona, Destinos destinos, String userId, String xRoadId,
                                     Map<String, PerfilRespuesta.Fuente> fuentes, List<String> avisos) {
        String nucleoId = persona.nucleoId();
        if (nucleoId == null || nucleoId.isBlank()) {
            fuentes.put("nucleos", new PerfilRespuesta.Fuente("SIN_NUCLEO", null, null,
                    "La persona no trae nucleoId"));
            avisos.add("La persona no tiene nucleoId: no se consultó el núcleo.");
            return null;
        }
        String url = nucleos.urlBuscar(nucleoId, destinos);
        try {
            RespuestaApi<String> respuesta = nucleos.buscar(nucleoId, destinos, userId, xRoadId);
            if (!respuesta.esExitosa()) {
                fuentes.put("nucleos", new PerfilRespuesta.Fuente("ERROR", respuesta.status(), url,
                        resumir(respuesta.cuerpo())));
                avisos.add("Núcleos respondió HTTP " + respuesta.status() + " para el nucleoId " + nucleoId + ".");
                return null;
            }
            NucleoDto nucleo = leer(respuesta.cuerpo(), NucleoDto.class, "nucleos");
            fuentes.put("nucleos", new PerfilRespuesta.Fuente("OK", respuesta.status(), url, null));
            return nucleo;
        } catch (ApiNoDisponibleException e) {
            fuentes.put("nucleos", new PerfilRespuesta.Fuente("NO_DISPONIBLE", 502, url, e.getMessage()));
            avisos.add("No se pudo conectar con núcleos para el nucleoId " + nucleoId + ".");
            return null;
        }
    }

    private JsonNode integrarDeudas(String ci, Destinos destinos, String userId, String xRoadId,
                                    Map<String, PerfilRespuesta.Fuente> fuentes, List<String> avisos) {
        String url = deudas.urlConsultar(ci, destinos);
        try {
            RespuestaApi<String> respuesta = deudas.consultar(ci, destinos, userId, xRoadId);
            if (!respuesta.esExitosa()) {
                String estado = respuesta.status() == 404 ? "SIN_REGISTRO" : "ERROR";
                fuentes.put("deudas", new PerfilRespuesta.Fuente(estado, respuesta.status(), url,
                        resumir(respuesta.cuerpo())));
                avisos.add("Deudas respondió HTTP " + respuesta.status() + " para el CI " + ci + ".");
                return null;
            }
            JsonNode nodo = leerNodo(respuesta.cuerpo(), "deudas");
            fuentes.put("deudas", new PerfilRespuesta.Fuente("OK", respuesta.status(), url, null));
            return nodo;
        } catch (ApiNoDisponibleException e) {
            fuentes.put("deudas", new PerfilRespuesta.Fuente("NO_DISPONIBLE", 502, url, e.getMessage()));
            avisos.add("No se pudo conectar con deudas para el CI " + ci + ".");
            return null;
        }
    }

    private List<ImpuestoDto> integrarImpuestos(Destinos destinos, String userId, String xRoadId,
                                                Map<String, PerfilRespuesta.Fuente> fuentes, List<String> avisos) {
        String url = deudas.urlImpuestos(destinos);
        try {
            RespuestaApi<String> respuesta = deudas.impuestos(destinos, userId, xRoadId);
            if (!respuesta.esExitosa()) {
                fuentes.put("impuestos", new PerfilRespuesta.Fuente("ERROR", respuesta.status(), url,
                        resumir(respuesta.cuerpo())));
                avisos.add("El catálogo de impuestos respondió HTTP " + respuesta.status() + ".");
                return null;
            }
            List<ImpuestoDto> lista = mapper.readValue(respuesta.cuerpo(), new TypeReference<>() {
            });
            fuentes.put("impuestos", new PerfilRespuesta.Fuente("OK", respuesta.status(), url, null));
            return lista;
        } catch (ApiNoDisponibleException e) {
            fuentes.put("impuestos", new PerfilRespuesta.Fuente("NO_DISPONIBLE", 502, url, e.getMessage()));
            avisos.add("No se pudo conectar con el catálogo de impuestos.");
            return null;
        } catch (JsonProcessingException e) {
            fuentes.put("impuestos", new PerfilRespuesta.Fuente("ERROR", 502, url,
                    "Respuesta de impuestos no es JSON válido"));
            avisos.add("El catálogo de impuestos devolvió una respuesta ilegible.");
            return null;
        }
    }

    /** Salud agregada de los tres servicios destino. */
    public Map<String, Object> salud(Destinos destinos, String userId, String xRoadId) {
        Map<String, Object> resultado = new LinkedHashMap<>();
        resultado.put("personas", saludDe(() -> personas.health(destinos, userId, xRoadId),
                personas.urlHealth(destinos)));
        resultado.put("nucleos", saludDe(() -> nucleos.health(destinos, userId, xRoadId),
                nucleos.urlHealth(destinos)));
        resultado.put("deudas", saludDe(() -> deudas.health(destinos, userId, xRoadId),
                deudas.urlHealth(destinos)));
        return resultado;
    }

    /** Estadísticas agregadas de personas y núcleos. */
    public Map<String, Object> stats(Destinos destinos, String userId, String xRoadId) {
        Map<String, Object> resultado = new LinkedHashMap<>();
        resultado.put("personas", statsDe(() -> personas.stats(destinos, userId, xRoadId),
                personas.urlStats(destinos)));
        resultado.put("nucleos", statsDe(() -> nucleos.stats(destinos, userId, xRoadId),
                nucleos.urlStats(destinos)));
        return resultado;
    }

    public ConfiguracionRespuesta configuracion() {
        ApiProperties p = http.properties();
        Map<String, ConfiguracionRespuesta.Servicio> servicios = new LinkedHashMap<>();
        servicios.put("personas", new ConfiguracionRespuesta.Servicio(
                p.servicios().personas().baseUrl(),
                Map.of("registrarNacido", p.servicios().personas().endpoints().registrarNacido(),
                        "listar", p.servicios().personas().endpoints().listar(),
                        "obtener", p.servicios().personas().endpoints().obtener(),
                        "stats", p.servicios().personas().endpoints().stats(),
                        "health", p.servicios().personas().endpoints().health())));
        servicios.put("nucleos", new ConfiguracionRespuesta.Servicio(
                p.servicios().nucleos().baseUrl(),
                Map.of("notificarNacimiento", p.servicios().nucleos().endpoints().notificarNacimiento(),
                        "listar", p.servicios().nucleos().endpoints().listar(),
                        "buscar", p.servicios().nucleos().endpoints().buscar(),
                        "stats", p.servicios().nucleos().endpoints().stats(),
                        "health", p.servicios().nucleos().endpoints().health())));
        servicios.put("deudas", new ConfiguracionRespuesta.Servicio(
                p.servicios().deudas().baseUrl(),
                Map.of("consultar", p.servicios().deudas().endpoints().consultar(),
                        "impuestos", p.servicios().deudas().endpoints().impuestos(),
                        "health", p.servicios().deudas().endpoints().health())));
        return new ConfiguracionRespuesta(
                http.version(), servicios,
                formato(p.connectTimeout()), formato(p.readTimeout()),
                new ConfiguracionRespuesta.XRoad(p.xRoad().enabled(), p.xRoad().client(), p.xRoad().userId()),
                new ConfiguracionRespuesta.Tls(p.tls().autoAcceptCertificates(),
                        p.tls().trustStore() != null, p.tls().trustStoreType(),
                        p.tls().keyStore() != null, p.tls().keyStoreType()));
    }

    public String urlServicio(ServicioDestino servicio, String path, Destinos destinos) {
        return http.urlPara(servicio, path, destinos);
    }

    private interface Llamada {
        RespuestaApi<String> ejecutar();
    }

    private Map<String, Object> saludDe(Llamada llamada, String url) {
        Map<String, Object> detalle = new LinkedHashMap<>();
        detalle.put("url", url);
        try {
            RespuestaApi<String> respuesta = llamada.ejecutar();
            detalle.put("estado", respuesta.esExitosa() ? "OK" : "ERROR");
            detalle.put("httpStatus", respuesta.status());
            detalle.put("respuesta", nodoOTexto(respuesta.cuerpo()));
        } catch (ApiNoDisponibleException e) {
            detalle.put("estado", "NO_DISPONIBLE");
            detalle.put("httpStatus", 502);
            detalle.put("respuesta", e.getMessage());
        }
        return detalle;
    }

    private Map<String, Object> statsDe(Llamada llamada, String url) {
        return saludDe(llamada, url);
    }

    private Object nodoOTexto(String cuerpo) {
        if (cuerpo == null || cuerpo.isBlank()) {
            return null;
        }
        try {
            return mapper.readTree(cuerpo);
        } catch (JsonProcessingException e) {
            return cuerpo;
        }
    }

    private <T> T leer(String cuerpo, Class<T> tipo, String servicio) {
        try {
            return mapper.readValue(cuerpo, tipo);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(
                    "El servicio " + servicio + " devolvió una respuesta ilegible: " + e.getOriginalMessage());
        }
    }

    private JsonNode leerNodo(String cuerpo, String servicio) {
        try {
            return cuerpo == null || cuerpo.isBlank() ? null : mapper.readTree(cuerpo);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(
                    "El servicio " + servicio + " devolvió una respuesta ilegible: " + e.getOriginalMessage());
        }
    }

    private Integer contarRegistros(JsonNode deudasNode) {
        if (deudasNode == null || deudasNode.isNull()) {
            return null;
        }
        if (deudasNode.isArray()) {
            return deudasNode.size();
        }
        if (deudasNode.isObject()) {
            return deudasNode.size();
        }
        return 1;
    }

    private String nombreCompleto(PersonaDto persona) {
        StringBuilder nombre = new StringBuilder();
        agregar(nombre, persona.nombre());
        agregar(nombre, persona.apellido1());
        agregar(nombre, persona.apellido2());
        return nombre.toString().trim();
    }

    private void agregar(StringBuilder destino, String parte) {
        if (parte != null && !parte.isBlank()) {
            if (!destino.isEmpty()) {
                destino.append(' ');
            }
            destino.append(parte.trim());
        }
    }

    private String resumir(String cuerpo) {
        if (cuerpo == null || cuerpo.isBlank()) {
            return null;
        }
        String texto = cuerpo.trim();
        return texto.length() > 300 ? texto.substring(0, 300) + "…" : texto;
    }

    private static String formato(Duration duracion) {
        long millis = duracion.toMillis();
        return millis % 1000 == 0 ? (millis / 1000) + "s" : millis + "ms";
    }
}
