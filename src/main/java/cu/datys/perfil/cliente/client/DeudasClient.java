package cu.datys.perfil.cliente.client;

import cu.datys.perfil.cliente.config.ApiProperties;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;

/**
 * Cliente del servicio de deudas. Solo se usa la operación de consultar las
 * deudas por carnet de identidad, que se integra con el CI de la persona.
 */
@Service
public class DeudasClient {

    private final ServicioHttpClient http;
    private final ApiProperties.Deudas.Endpoints endpoints;

    public DeudasClient(ServicioHttpClient http) {
        this.http = http;
        this.endpoints = http.properties().servicios().deudas().endpoints();
    }

    public RespuestaApi<String> consultar(String carnetIdentidad, Destinos destinos,
                                          String userId, String xRoadId) {
        return http.invoke(ServicioDestino.DEUDAS, "GET", rutaConsultar(carnetIdentidad),
                null, destinos, userId, xRoadId);
    }

    public String urlConsultar(String carnetIdentidad, Destinos destinos) {
        return http.urlPara(ServicioDestino.DEUDAS, rutaConsultar(carnetIdentidad), destinos);
    }

    private String rutaConsultar(String carnetIdentidad) {
        if (carnetIdentidad == null || carnetIdentidad.isBlank()) {
            throw new IllegalArgumentException("El parámetro carnetIdentidad es obligatorio");
        }
        return endpoints.consultar().replace("{carnetIdentidad}",
                UriUtils.encodePathSegment(carnetIdentidad.trim(), StandardCharsets.UTF_8));
    }
}
