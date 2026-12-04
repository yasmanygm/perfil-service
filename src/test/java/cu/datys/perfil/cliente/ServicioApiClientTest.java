package cu.datys.perfil.cliente;

import cu.datys.perfil.cliente.client.PerfilApiClient;
import cu.datys.perfil.cliente.client.RespuestaApi;
import cu.datys.perfil.cliente.config.ApiProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ServicioApiClientTest {

    private ApiProperties propiedades(boolean xRoad) {
        return new ApiProperties("http://api-perfil:8080", Duration.ofSeconds(5), Duration.ofSeconds(15),
                new ApiProperties.Endpoints(null, null),
                new ApiProperties.XRoad(xRoad, xRoad ? "INSTANCIA/COM/4321/GD" : "", "CU000"),
                new ApiProperties.Tls(false, null, null, null, null, null, null));
    }

    private PerfilApiClient cliente(boolean xRoad, MockRestServiceServer[] serverHolder) {
        RestClient.Builder builder = RestClient.builder();
        serverHolder[0] = MockRestServiceServer.bindTo(builder).build();
        ObjectProvider<BuildProperties> sinBuildInfo = new ObjectProvider<>() {
            @Override public BuildProperties getObject() { return null; }
            @Override public BuildProperties getObject(Object... args) { return null; }
            @Override public BuildProperties getIfAvailable() { return null; }
            @Override public BuildProperties getIfUnique() { return null; }
        };
        return new PerfilApiClient(builder, propiedades(xRoad), sinBuildInfo);
    }

    @Test
    void invokeEnviaCabecerasXRoadYPropagaRespuesta() {
        MockRestServiceServer[] holder = new MockRestServiceServer[1];
        PerfilApiClient client = cliente(true, holder);
        holder[0].expect(requestTo("http://api-perfil:8080/api/perfil"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(PerfilApiClient.XROAD_CLIENT_HEADER, "INSTANCIA/COM/4321/GD"))
                .andExpect(header(PerfilApiClient.XROAD_ID_HEADER, "id-123"))
                .andExpect(header(PerfilApiClient.XROAD_USER_ID_HEADER, "CU999"))
                .andExpect(content().json("{\"nombre\":\"Ana\"}"))
                .andRespond(withSuccess("{\"ok\":true}", MediaType.APPLICATION_JSON)
                        .header(PerfilApiClient.XROAD_SERVICE_HEADER, "INSTANCIA/COM/1234/Identidad/perfil"));
        RespuestaApi<String> respuesta = client.invoke("POST", "/api/perfil", "{\"nombre\":\"Ana\"}",
                null, client.resolverUserId("CU999"), "id-123");
        assertEquals(200, respuesta.status());
        assertTrue(respuesta.cuerpo().contains("ok"));
        assertEquals("INSTANCIA/COM/1234/Identidad/perfil",
                respuesta.cabecera(PerfilApiClient.XROAD_SERVICE_HEADER));
        holder[0].verify();
    }

    @Test
    void invokePropagaErrorHttpDelDestino() {
        MockRestServiceServer[] holder = new MockRestServiceServer[1];
        PerfilApiClient client = cliente(false, holder);
        holder[0].expect(requestTo("http://api-perfil:8080/api/perfil/9"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.NOT_FOUND)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"no existe\"}"));
        RespuestaApi<String> respuesta = client.invoke("GET", "/api/perfil/9", null, null, null, null);
        assertEquals(404, respuesta.status());
        assertTrue(respuesta.cuerpo().contains("no existe"));
    }

    @Test
    void targetInvalidoEs400Local() {
        MockRestServiceServer[] holder = new MockRestServiceServer[1];
        PerfilApiClient client = cliente(false, holder);
        assertThrows(IllegalArgumentException.class,
                () -> client.invoke("GET", "/api/perfil", null, "ftp://mal", null, null));
    }
}
