package cu.datys.perfil.cliente.client;

import cu.datys.perfil.cliente.config.ApiProperties;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;

/**
 * Cliente del servicio de núcleos. Solo se usa la operación de buscar el
 * núcleo por su {@code nucleoId}, que se integra con el de la persona.
 */
@Service
public class NucleosClient {

    private final ServicioHttpClient http;
    private final ApiProperties.Nucleos.Endpoints endpoints;

    public NucleosClient(ServicioHttpClient http) {
        this.http = http;
        this.endpoints = http.properties().servicios().nucleos().endpoints();
    }

    public RespuestaApi<String> buscar(String nucleoId, Destinos destinos, String userId, String xRoadId) {
        return http.invoke(ServicioDestino.NUCLEOS, "GET", rutaBuscar(nucleoId), null, destinos, userId, xRoadId);
    }

    public String urlBuscar(String nucleoId, Destinos destinos) {
        return http.urlPara(ServicioDestino.NUCLEOS, rutaBuscar(nucleoId), destinos);
    }

    private String rutaBuscar(String nucleoId) {
        if (nucleoId == null || nucleoId.isBlank()) {
            throw new IllegalArgumentException("El parámetro nucleoId es obligatorio");
        }
        return endpoints.buscar().replace("{nucleoId}",
                UriUtils.encodePathSegment(nucleoId.trim(), StandardCharsets.UTF_8));
    }
}
