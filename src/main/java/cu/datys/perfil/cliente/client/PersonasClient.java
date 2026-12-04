package cu.datys.perfil.cliente.client;

import cu.datys.perfil.cliente.config.ApiProperties;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;

/**
 * Cliente del servicio de personas. Solo se usa la operación de obtener la
 * persona por CI, que es la fuente principal del perfil integrado.
 */
@Service
public class PersonasClient {

    private final ServicioHttpClient http;
    private final ApiProperties.Personas.Endpoints endpoints;

    public PersonasClient(ServicioHttpClient http) {
        this.http = http;
        this.endpoints = http.properties().servicios().personas().endpoints();
    }

    public RespuestaApi<String> obtener(String ci, Destinos destinos, String userId, String xRoadId) {
        return http.invoke(ServicioDestino.PERSONAS, "GET", rutaObtener(ci), null, destinos, userId, xRoadId);
    }

    public String urlObtener(String ci, Destinos destinos) {
        return http.urlPara(ServicioDestino.PERSONAS, rutaObtener(ci), destinos);
    }

    private String rutaObtener(String ci) {
        return endpoints.obtener().replace("{ci}", segmento(ci, "ci"));
    }

    private String segmento(String valor, String nombre) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException("El parámetro " + nombre + " es obligatorio");
        }
        return UriUtils.encodePathSegment(valor.trim(), StandardCharsets.UTF_8);
    }
}
