package cu.datys.perfil.cliente.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import cu.datys.perfil.cliente.client.DeudasClient;
import cu.datys.perfil.cliente.client.Destinos;
import cu.datys.perfil.cliente.client.NucleosClient;
import cu.datys.perfil.cliente.client.PersonasClient;
import cu.datys.perfil.cliente.client.RespuestaApi;
import cu.datys.perfil.cliente.client.ServicioHttpClient;
import cu.datys.perfil.cliente.dto.PerfilRespuesta;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PerfilServiceTest {

    private PersonasClient personas;
    private NucleosClient nucleos;
    private DeudasClient deudas;
    private PerfilService service;

    private static RespuestaApi<String> ok(String cuerpo) {
        return new RespuestaApi<>(200, cuerpo, new HttpHeaders());
    }

    @BeforeEach
    void preparar() {
        personas = mock(PersonasClient.class);
        nucleos = mock(NucleosClient.class);
        deudas = mock(DeudasClient.class);
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        service = new PerfilService(mock(ServicioHttpClient.class), personas, nucleos, deudas, mapper);
        when(personas.urlObtener(eq("85031234567"), any())).thenReturn("http://personas:8083/api/personas/85031234567");
        when(nucleos.urlBuscar(eq("N1"), any())).thenReturn("http://nucleos:8085/api/nucleos/N1");
        when(deudas.urlConsultar(eq("85031234567"), any())).thenReturn("http://deudas:7000/api/deudas/85031234567");
    }

    @Test
    void integraPersonaNucleoYDeudas() {
        when(personas.obtener(eq("85031234567"), any(), isNull(), isNull())).thenReturn(ok(
                "{\"ci\":\"85031234567\",\"nombre\":\"Ana\",\"apellido1\":\"Pérez\",\"apellido2\":\"Ruiz\","
                        + "\"sexo\":\"F\",\"fechaNacimiento\":\"1985-03-12\",\"provincia\":\"La Habana\","
                        + "\"municipio\":\"Plaza\",\"nucleoId\":\"N1\"}"));
        when(nucleos.buscar(eq("N1"), any(), isNull(), isNull())).thenReturn(ok(
                "{\"id\":7,\"nucleoId\":\"N1\",\"direccion\":\"Calle 1\",\"miembros\":4,\"dietaBase\":\"basica\"}"));
        when(deudas.consultar(eq("85031234567"), any(), isNull(), isNull())).thenReturn(ok(
                "{\"carnetIdentidad\":\"85031234567\",\"tieneDeuda\":true,\"valor\":150.5,\"lugar\":\"ONAT\"}"));

        PerfilService.ResultadoPerfil resultado =
                service.consultarPerfil("85031234567", Destinos.ninguno(), null, null);

        PerfilRespuesta perfil = resultado.perfil();
        assertNotNull(perfil);
        assertEquals("Ana Pérez Ruiz", perfil.resumen().nombreCompleto());
        assertTrue(perfil.resumen().tieneNucleo());
        assertEquals(4, perfil.resumen().miembrosNucleo());
        assertEquals("basica", perfil.resumen().dietaBase());
        assertEquals("OK", perfil.fuentes().get("nucleos").estado());
        assertEquals("OK", perfil.fuentes().get("deudas").estado());
        assertEquals(1, perfil.resumen().registrosDeuda());
        assertTrue(perfil.avisos().isEmpty());
    }

    @Test
    void sinDeudaRegistrosEsCero() {
        when(personas.obtener(eq("85031234567"), any(), isNull(), isNull())).thenReturn(ok(
                "{\"ci\":\"85031234567\",\"nombre\":\"Ana\",\"nucleoId\":\"N1\"}"));
        when(nucleos.buscar(eq("N1"), any(), isNull(), isNull())).thenReturn(ok(
                "{\"id\":7,\"nucleoId\":\"N1\",\"miembros\":4,\"dietaBase\":\"basica\"}"));
        when(deudas.consultar(eq("85031234567"), any(), isNull(), isNull())).thenReturn(ok(
                "{\"carnetIdentidad\":\"85031234567\",\"tieneDeuda\":false,\"valor\":null,\"lugar\":null}"));

        PerfilRespuesta perfil = service.consultarPerfil(
                "85031234567", Destinos.ninguno(), null, null).perfil();

        assertNotNull(perfil);
        assertEquals(0, perfil.resumen().registrosDeuda());
        assertEquals("OK", perfil.resumen().estadoDeudas());
    }

    @Test
    void nucleoConErrorDevuelvePerfilParcial() {
        when(personas.obtener(eq("85031234567"), any(), isNull(), isNull())).thenReturn(ok(
                "{\"ci\":\"85031234567\",\"nombre\":\"Ana\",\"nucleoId\":\"N1\"}"));
        when(nucleos.buscar(eq("N1"), any(), isNull(), isNull())).thenReturn(
                new RespuestaApi<>(500, "{\"error\":\"boom\"}", new HttpHeaders()));
        when(deudas.consultar(eq("85031234567"), any(), isNull(), isNull())).thenReturn(ok("{}"));

        PerfilRespuesta perfil = service.consultarPerfil(
                "85031234567", Destinos.ninguno(), null, null).perfil();

        assertNotNull(perfil);
        assertNull(perfil.nucleo());
        assertEquals("ERROR", perfil.fuentes().get("nucleos").estado());
        assertEquals("OK", perfil.fuentes().get("deudas").estado());
        assertEquals(1, perfil.avisos().size());
    }

    @Test
    void personaSinNucleoIdNoConsultaNucleos() {
        when(personas.obtener(eq("85031234567"), any(), isNull(), isNull())).thenReturn(ok(
                "{\"ci\":\"85031234567\",\"nombre\":\"Ana\"}"));
        when(deudas.consultar(eq("85031234567"), any(), isNull(), isNull())).thenReturn(ok("[]"));

        PerfilRespuesta perfil = service.consultarPerfil(
                "85031234567", Destinos.ninguno(), null, null).perfil();

        assertNotNull(perfil);
        assertEquals("SIN_NUCLEO", perfil.fuentes().get("nucleos").estado());
        assertEquals(0, perfil.resumen().registrosDeuda());
    }

    @Test
    void errorDePersonasSePropaga() {
        when(personas.obtener(eq("85031234567"), any(), isNull(), isNull())).thenReturn(
                new RespuestaApi<>(404, "{\"error\":\"no existe\"}", new HttpHeaders()));

        PerfilService.ResultadoPerfil resultado =
                service.consultarPerfil("85031234567", Destinos.ninguno(), null, null);

        assertTrue(resultado.esError());
        assertEquals(404, resultado.errorPersonas().status());
    }
}
