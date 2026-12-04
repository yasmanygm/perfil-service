package cu.datys.perfil.cliente.controller;

import cu.datys.perfil.cliente.client.PersonasClient;
import cu.datys.perfil.cliente.client.RespuestaApi;
import cu.datys.perfil.cliente.client.ServicioHttpClient;
import cu.datys.perfil.cliente.dto.ConfiguracionRespuesta;
import cu.datys.perfil.cliente.dto.PerfilRespuesta;
import cu.datys.perfil.cliente.dto.PersonaDto;
import cu.datys.perfil.cliente.service.PerfilService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PerfilController.class)
class ServicioControllerTest {

    @Autowired
    MockMvc mvc;

    @MockBean
    ServicioHttpClient http;
    @MockBean
    PersonasClient personas;
    @MockBean
    PerfilService perfilService;

    @Test
    void configDevuelveTresServicios() throws Exception {
        when(perfilService.configuracion()).thenReturn(new ConfiguracionRespuesta(
                "1.2.0",
                Map.of("personas", new ConfiguracionRespuesta.Servicio("http://172.24.36.4:8083",
                                Map.of("obtener", "/api/personas/{ci}")),
                        "nucleos", new ConfiguracionRespuesta.Servicio("http://172.24.36.4:8085",
                                Map.of("buscar", "/api/nucleos/{nucleoId}")),
                        "deudas", new ConfiguracionRespuesta.Servicio("http://172.24.36.4:7000",
                                Map.of("consultar", "/api/deudas/{carnetIdentidad}"))),
                "5s", "15s",
                new ConfiguracionRespuesta.XRoad(false, "", ""),
                new ConfiguracionRespuesta.Tls(false, false, "PKCS12", false, "PKCS12")));
        mvc.perform(get("/api/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value("1.2.0"))
                .andExpect(jsonPath("$.servicios.personas.baseUrl").value("http://172.24.36.4:8083"))
                .andExpect(jsonPath("$.servicios.personas.endpoints.obtener").value("/api/personas/{ci}"))
                .andExpect(jsonPath("$.servicios.nucleos.baseUrl").value("http://172.24.36.4:8085"))
                .andExpect(jsonPath("$.servicios.deudas.baseUrl").value("http://172.24.36.4:7000"));
    }

    @Test
    void healthEsLocalSinLlamarDestinos() throws Exception {
        Map<String, Object> salud = new LinkedHashMap<>();
        salud.put("estado", "OK");
        salud.put("version", "1.2.0");
        when(perfilService.saludLocal()).thenReturn(salud);
        mvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("OK"))
                .andExpect(jsonPath("$.version").value("1.2.0"));
    }

    @Test
    void perfilIntegradoDevuelvePersonaYFuentes() throws Exception {
        when(personas.urlObtener(eq("85031234567"), any()))
                .thenReturn("http://personas:8083/api/personas/85031234567");
        PersonaDto persona = new PersonaDto("85031234567", "Ana", "F", null, null, null,
                "La Habana", "Plaza", "N1", "Pérez", "Ruiz", null);
        PerfilRespuesta perfil = new PerfilRespuesta("85031234567", persona, null, null,
                new PerfilRespuesta.Resumen("Ana Pérez Ruiz", "N1", false, null, null, "OK", 0),
                Map.of("personas", new PerfilRespuesta.Fuente("OK", 200,
                                "http://personas:8083/api/personas/85031234567", null),
                        "nucleos", new PerfilRespuesta.Fuente("OK", 200,
                                "http://nucleos:8085/api/nucleos/N1", null),
                        "deudas", new PerfilRespuesta.Fuente("OK", 200,
                                "http://deudas:7000/api/deudas/85031234567", null)),
                List.of());
        when(perfilService.consultarPerfil(eq("85031234567"), any(), any(), any()))
                .thenReturn(new PerfilService.ResultadoPerfil(perfil, null));
        mvc.perform(get("/api/perfil/85031234567"))
                .andExpect(status().isOk())
                .andExpect(header().string(PerfilController.UPSTREAM_HEADER,
                        "http://personas:8083/api/personas/85031234567"))
                .andExpect(header().string("X-Upstream-Nucleos-Url", "http://nucleos:8085/api/nucleos/N1"))
                .andExpect(jsonPath("$.persona.ci").value("85031234567"))
                .andExpect(jsonPath("$.resumen.nombreCompleto").value("Ana Pérez Ruiz"))
                .andExpect(jsonPath("$.fuentes.deudas.estado").value("OK"));
    }

    @Test
    void perfilPropaga404DePersonas() throws Exception {
        when(personas.urlObtener(eq("000"), any())).thenReturn("http://personas:8083/api/personas/000");
        when(perfilService.consultarPerfil(eq("000"), any(), any(), any()))
                .thenReturn(new PerfilService.ResultadoPerfil(null,
                        new RespuestaApi<>(404, "{\"error\":\"no existe\"}", new HttpHeaders())));
        mvc.perform(get("/api/perfil/000"))
                .andExpect(status().isNotFound())
                .andExpect(content().string("{\"error\":\"no existe\"}"));
    }

    @Test
    void endpointsRetiradosDevuelven404() throws Exception {
        mvc.perform(get("/api/personas")).andExpect(status().isNotFound());
        mvc.perform(get("/api/personas/85031234567")).andExpect(status().isNotFound());
        mvc.perform(get("/api/nucleos")).andExpect(status().isNotFound());
        mvc.perform(get("/api/nucleos/N1")).andExpect(status().isNotFound());
        mvc.perform(get("/api/deudas/85031234567")).andExpect(status().isNotFound());
        mvc.perform(get("/api/impuestos")).andExpect(status().isNotFound());
        // /api/perfil/stats ya no existe como endpoint: "stats" se trata como un CI
        // y personas responde 404, que se propaga.
        when(personas.urlObtener(eq("stats"), any())).thenReturn("http://personas:8083/api/personas/stats");
        when(perfilService.consultarPerfil(eq("stats"), any(), any(), any()))
                .thenReturn(new PerfilService.ResultadoPerfil(null,
                        new RespuestaApi<>(404, "{\"error\":\"no existe\"}", new HttpHeaders())));
        mvc.perform(get("/api/perfil/stats")).andExpect(status().isNotFound());
    }
}
