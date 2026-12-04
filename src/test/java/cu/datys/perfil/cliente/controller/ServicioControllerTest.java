package cu.datys.perfil.cliente.controller;

import cu.datys.perfil.cliente.client.PerfilApiClient;
import cu.datys.perfil.cliente.client.RespuestaApi;
import cu.datys.perfil.cliente.dto.ConfiguracionRespuesta;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PerfilController.class)
class ServicioControllerTest {

    @Autowired
    MockMvc mvc;

    @MockBean
    PerfilApiClient client;

    @Test
    void configDevuelveConfiguracionEfectiva() throws Exception {
        when(client.configuracion()).thenReturn(new ConfiguracionRespuesta(
                "0.1.0", "http://api-perfil:8080",
                new ConfiguracionRespuesta.Endpoints("/api/health", "/api/perfil", "POST /api/invoke"),
                "5s", "15s",
                new ConfiguracionRespuesta.XRoad(false, "", ""),
                new ConfiguracionRespuesta.Tls(false, false, "PKCS12", false, "PKCS12")));
        mvc.perform(get("/api/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value("0.1.0"))
                .andExpect(jsonPath("$.endpoints.perfil").value("/api/perfil"));
    }

    @Test
    void invokeDevuelveEstadoYUrlReal() throws Exception {
        when(client.urlPara(eq("/api/perfil"), isNull())).thenReturn("http://api-perfil:8080/api/perfil");
        when(client.nuevoIdXRoad()).thenReturn("id-1");
        when(client.resolverUserId(anyString())).thenReturn("CU1");
        HttpHeaders headers = new HttpHeaders();
        headers.set(PerfilApiClient.XROAD_SERVICE_HEADER, "INSTANCIA/COM/1234/Identidad/perfil");
        when(client.invoke(eq("GET"), eq("/api/perfil"), isNull(), isNull(), eq("CU1"), eq("id-1")))
                .thenReturn(new RespuestaApi<>(200, "{\"ok\":true}", headers));
        mvc.perform(post("/api/invoke")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(PerfilApiClient.XROAD_USER_ID_HEADER, "CU1")
                        .content("{\"method\":\"GET\",\"path\":\"/api/perfil\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string(PerfilController.UPSTREAM_HEADER, "http://api-perfil:8080/api/perfil"))
                .andExpect(header().string(PerfilApiClient.XROAD_ID_HEADER, "id-1"))
                .andExpect(content().string("{\"ok\":true}"));
    }
}
