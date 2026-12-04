package cu.datys.perfil.cliente.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import cu.datys.perfil.cliente.config.ApiProperties;
import cu.datys.perfil.cliente.dto.NacidoRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;

/** Cliente del servicio de personas (perfil base por CI). */
@Service
public class PersonasClient {

    private final ServicioHttpClient http;
    private final ApiProperties.Personas.Endpoints endpoints;
    private final ObjectMapper mapper;

    public PersonasClient(ServicioHttpClient http, ObjectMapper mapper) {
        this.http = http;
        this.endpoints = http.properties().servicios().personas().endpoints();
        this.mapper = mapper;
    }

    public RespuestaApi<String> obtener(String ci, Destinos destinos, String userId, String xRoadId) {
        return http.invoke(ServicioDestino.PERSONAS, "GET", rutaObtener(ci), null, destinos, userId, xRoadId);
    }

    public RespuestaApi<String> listar(Destinos destinos, String userId, String xRoadId) {
        return http.invoke(ServicioDestino.PERSONAS, "GET", endpoints.listar(), null, destinos, userId, xRoadId);
    }

    public RespuestaApi<String> registrarNacido(String ciPadre, NacidoRequest nacido,
                                                Destinos destinos, String userId, String xRoadId) {
        return http.invoke(ServicioDestino.PERSONAS, "POST", rutaRegistrarNacido(ciPadre),
                json(nacido), destinos, userId, xRoadId);
    }

    public RespuestaApi<String> stats(Destinos destinos, String userId, String xRoadId) {
        return http.invoke(ServicioDestino.PERSONAS, "GET", endpoints.stats(), null, destinos, userId, xRoadId);
    }

    public RespuestaApi<String> health(Destinos destinos, String userId, String xRoadId) {
        return http.invoke(ServicioDestino.PERSONAS, "GET", endpoints.health(), null, destinos, userId, xRoadId);
    }

    public String urlObtener(String ci, Destinos destinos) {
        return http.urlPara(ServicioDestino.PERSONAS, rutaObtener(ci), destinos);
    }

    public String urlListar(Destinos destinos) {
        return http.urlPara(ServicioDestino.PERSONAS, endpoints.listar(), destinos);
    }

    public String urlRegistrarNacido(String ciPadre, Destinos destinos) {
        return http.urlPara(ServicioDestino.PERSONAS, rutaRegistrarNacido(ciPadre), destinos);
    }

    public String urlStats(Destinos destinos) {
        return http.urlPara(ServicioDestino.PERSONAS, endpoints.stats(), destinos);
    }

    public String urlHealth(Destinos destinos) {
        return http.urlPara(ServicioDestino.PERSONAS, endpoints.health(), destinos);
    }

    private String rutaObtener(String ci) {
        return endpoints.obtener().replace("{ci}", segmento(ci, "ci"));
    }

    private String rutaRegistrarNacido(String ciPadre) {
        return endpoints.registrarNacido().replace("{ciPadre}", segmento(ciPadre, "ciPadre"));
    }

    private String segmento(String valor, String nombre) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException("El parámetro " + nombre + " es obligatorio");
        }
        return UriUtils.encodePathSegment(valor.trim(), StandardCharsets.UTF_8);
    }

    private String json(Object cuerpo) {
        try {
            return mapper.writeValueAsString(cuerpo);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("No se pudo serializar el cuerpo JSON: " + e.getOriginalMessage());
        }
    }
}
