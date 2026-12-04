package cu.datys.perfil.cliente;

import cu.datys.perfil.cliente.client.Destinos;
import cu.datys.perfil.cliente.client.RespuestaApi;
import cu.datys.perfil.cliente.client.ServicioDestino;
import cu.datys.perfil.cliente.client.ServicioHttpClient;
import cu.datys.perfil.cliente.config.ApiProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ServicioApiClientTest {

    private ApiProperties propiedades(boolean xRoad) {
        return new ApiProperties(
                new ApiProperties.Servicios(
                        new ApiProperties.Personas("http://personas:8083", null),
                        new ApiProperties.Nucleos("http://nucleos:8085", null),
                        new ApiProperties.Deudas("http://deudas:7000", null)),
                Duration.ofSeconds(5), Duration.ofSeconds(15),
                new ApiProperties.XRoad(xRoad, xRoad ? "INSTANCIA/COM/4321/GD" : "", "CU000"),
                new ApiProperties.Tls(false, null, null, null, null, null, null));
    }

    private ServicioHttpClient cliente(boolean xRoad, MockRestServiceServer[] holder) {
        RestClient.Builder builder = RestClient.builder();
        holder[0] = MockRestServiceServer.bindTo(builder).build();
        ObjectProvider<BuildProperties> sinBuildInfo = new ObjectProvider<>() {
            @Override public BuildProperties getObject() { return null; }
            @Override public BuildProperties getObject(Object... args) { return null; }
            @Override public BuildProperties getIfAvailable() { return null; }
            @Override public BuildProperties getIfUnique() { return null; }
        };
        return new ServicioHttpClient(builder, propiedades(xRoad), sinBuildInfo);
    }

    @Test
    void invokePersonasEnviaCabecerasXRoad() {
        MockRestServiceServer[] holder = new MockRestServiceServer[1];
        ServicioHttpClient client = cliente(true, holder);
        holder[0].expect(requestTo("http://personas:8083/api/personas/85031234567"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(ServicioHttpClient.XROAD_CLIENT_HEADER, "INSTANCIA/COM/4321/GD"))
                .andExpect(header(ServicioHttpClient.XROAD_ID_HEADER, "id-123"))
                .andExpect(header(ServicioHttpClient.XROAD_USER_ID_HEADER, "CU999"))
                .andRespond(withSuccess("{\"ci\":\"85031234567\"}", MediaType.APPLICATION_JSON)
                        .header(ServicioHttpClient.XROAD_SERVICE_HEADER, "INSTANCIA/COM/1234/Identidad/personas"));
        RespuestaApi<String> respuesta = client.invoke(ServicioDestino.PERSONAS, "GET",
                "/api/personas/85031234567", null, Destinos.ninguno(),
                client.resolverUserId("CU999"), "id-123");
        assertEquals(200, respuesta.status());
        assertEquals("INSTANCIA/COM/1234/Identidad/personas",
                respuesta.cabecera(ServicioHttpClient.XROAD_SERVICE_HEADER));
        holder[0].verify();
    }

    @Test
    void invokeNucleosPropagaErrorHttp() {
        MockRestServiceServer[] holder = new MockRestServiceServer[1];
        ServicioHttpClient client = cliente(false, holder);
        holder[0].expect(requestTo("http://nucleos:8085/api/nucleos/N9"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"no existe\"}"));
        RespuestaApi<String> respuesta = client.invoke(ServicioDestino.NUCLEOS, "GET",
                "/api/nucleos/N9", null, Destinos.ninguno(), null, null);
        assertEquals(404, respuesta.status());
        assertTrue(respuesta.cuerpo().contains("no existe"));
    }

    @Test
    void targetInvalidoEs400Local() {
        MockRestServiceServer[] holder = new MockRestServiceServer[1];
        ServicioHttpClient client = cliente(false, holder);
        assertThrows(IllegalArgumentException.class, () -> client.invoke(
                ServicioDestino.DEUDAS, "GET", "/api/deudas/85031234567", null,
                new Destinos(null, null, "ftp://mal"), null, null));
    }
}
