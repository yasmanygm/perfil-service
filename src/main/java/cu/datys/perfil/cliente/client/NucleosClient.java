package cu.datys.perfil.cliente.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import cu.datys.perfil.cliente.config.ApiProperties;
import cu.datys.perfil.cliente.dto.NotificacionNacimientoRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;

/** Cliente del servicio de núcleos (se integra con el nucleoId de la persona). */
@Service
public class NucleosClient {

    private final ServicioHttpClient http;
    private final ApiProperties.Nucleos.Endpoints endpoints;
    private final ObjectMapper mapper;

    public NucleosClient(ServicioHttpClient http, ObjectMapper mapper) {
        this.http = http;
        this.endpoints = http.properties().servicios().nucleos().endpoints();
        this.mapper = mapper;
    }

    public RespuestaApi<String> buscar(String nucleoId, Destinos destinos, String userId, String xRoadId) {
        return http.invoke(ServicioDestino.NUCLEOS, "GET", rutaBuscar(nucleoId), null, destinos, userId, xRoadId);
    }

    public RespuestaApi<String> listar(Destinos destinos, String userId, String xRoadId) {
        return http.invoke(ServicioDestino.NUCLEOS, "GET", endpoints.listar(), null, destinos, userId, xRoadId);
    }

    public RespuestaApi<String> notificarNacimiento(NotificacionNacimientoRequest notificacion,
                                                    Destinos destinos, String userId, String xRoadId) {
        return http.invoke(ServicioDestino.NUCLEOS, "POST", endpoints.notificarNacimiento(),
                json(notificacion), destinos, userId, xRoadId);
    }

    public RespuestaApi<String> stats(Destinos destinos, String userId, String xRoadId) {
        return http.invoke(ServicioDestino.NUCLEOS, "GET", endpoints.stats(), null, destinos, userId, xRoadId);
    }

    public RespuestaApi<String> health(Destinos destinos, String userId, String xRoadId) {
        return http.invoke(ServicioDestino.NUCLEOS, "GET", endpoints.health(), null, destinos, userId, xRoadId);
    }

    public String urlBuscar(String nucleoId, Destinos destinos) {
        return http.urlPara(ServicioDestino.NUCLEOS, rutaBuscar(nucleoId), destinos);
    }

    public String urlListar(Destinos destinos) {
        return http.urlPara(ServicioDestino.NUCLEOS, endpoints.listar(), destinos);
    }

    public String urlNotificar(Destinos destinos) {
        return http.urlPara(ServicioDestino.NUCLEOS, endpoints.notificarNacimiento(), destinos);
    }

    public String urlStats(Destinos destinos) {
        return http.urlPara(ServicioDestino.NUCLEOS, endpoints.stats(), destinos);
    }

    public String urlHealth(Destinos destinos) {
        return http.urlPara(ServicioDestino.NUCLEOS, endpoints.health(), destinos);
    }

    private String rutaBuscar(String nucleoId) {
        if (nucleoId == null || nucleoId.isBlank()) {
            throw new IllegalArgumentException("El parámetro nucleoId es obligatorio");
        }
        return endpoints.buscar().replace("{nucleoId}",
                UriUtils.encodePathSegment(nucleoId.trim(), StandardCharsets.UTF_8));
    }

    private String json(Object cuerpo) {
        try {
            return mapper.writeValueAsString(cuerpo);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("No se pudo serializar el cuerpo JSON: " + e.getOriginalMessage());
        }
    }
}
