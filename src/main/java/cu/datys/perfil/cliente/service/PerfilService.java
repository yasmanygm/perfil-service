package cu.datys.perfil.cliente.service;

import com.fasterxml.jackson.core.JsonProcessingException;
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
 * <p>Consultar un perfil por CI usa solo tres endpoints: 1) obtener la
 * persona en el servicio de personas (fuente principal; su error se
 * propaga), 2) buscar el núcleo con el {@code nucleoId} de la persona,
 * 3) consultar las deudas con el CI. Si núcleos o deudas fallan, el perfil
 * se devuelve parcial con avisos, para que la web muestre lo que sí se pudo
 * integrar.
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

    public ResultadoPerfil consultarPerfil(String ci, Destinos destinos, String userId, String xRoadId) {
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
                persona, nucleo, deudasNode, resumen, fuentes, avisos);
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

    /** Salud local del servicio (no llama a los servicios destino). */
    public Map<String, Object> saludLocal() {
        Map<String, Object> salud = new LinkedHashMap<>();
        salud.put("estado", "OK");
        salud.put("version", http.version());
        salud.put("servicios", Map.of(
                "personas", http.baseConfigurada(ServicioDestino.PERSONAS),
                "nucleos", http.baseConfigurada(ServicioDestino.NUCLEOS),
                "deudas", http.baseConfigurada(ServicioDestino.DEUDAS)));
        return salud;
    }

    public ConfiguracionRespuesta configuracion() {
        ApiProperties p = http.properties();
        Map<String, ConfiguracionRespuesta.Servicio> servicios = new LinkedHashMap<>();
        servicios.put("personas", new ConfiguracionRespuesta.Servicio(
                p.servicios().personas().baseUrl(),
                Map.of("obtener", p.servicios().personas().endpoints().obtener())));
        servicios.put("nucleos", new ConfiguracionRespuesta.Servicio(
                p.servicios().nucleos().baseUrl(),
                Map.of("buscar", p.servicios().nucleos().endpoints().buscar())));
        servicios.put("deudas", new ConfiguracionRespuesta.Servicio(
                p.servicios().deudas().baseUrl(),
                Map.of("consultar", p.servicios().deudas().endpoints().consultar())));
        return new ConfiguracionRespuesta(
                http.version(), servicios,
                formato(p.connectTimeout()), formato(p.readTimeout()),
                new ConfiguracionRespuesta.XRoad(p.xRoad().enabled(), p.xRoad().client(), p.xRoad().userId()),
                new ConfiguracionRespuesta.Tls(p.tls().autoAcceptCertificates(),
                        p.tls().trustStore() != null, p.tls().trustStoreType(),
                        p.tls().keyStore() != null, p.tls().keyStoreType()));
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

    /**
     * Registros de deuda según la respuesta del servicio: arreglo → su
     * tamaño; objeto con {@code tieneDeuda} → 1 si tiene deuda, 0 si no;
     * cualquier otro objeto → 1.
     */
    private Integer contarRegistros(JsonNode deudasNode) {
        if (deudasNode == null || deudasNode.isNull()) {
            return null;
        }
        if (deudasNode.isArray()) {
            return deudasNode.size();
        }
        if (deudasNode.isObject()) {
            JsonNode tieneDeuda = deudasNode.get("tieneDeuda");
            if (tieneDeuda != null && tieneDeuda.isBoolean()) {
                return tieneDeuda.asBoolean() ? 1 : 0;
            }
            return 1;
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
