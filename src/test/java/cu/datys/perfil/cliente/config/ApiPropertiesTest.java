package cu.datys.perfil.cliente.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ApiPropertiesTest {

    @Test
    void serviciosConDefectoDelOpenApi() {
        ApiProperties.Servicios servicios = new ApiProperties.Servicios(null, null, null);
        assertEquals("http://172.24.36.4:8083", servicios.personas().baseUrl());
        assertEquals("/api/personas/{ci}", servicios.personas().endpoints().obtener());
        assertEquals("/api/personas/{ciPadre}/nacido", servicios.personas().endpoints().registrarNacido());
        assertEquals("http://172.24.36.4:8085", servicios.nucleos().baseUrl());
        assertEquals("/api/nucleos/{nucleoId}", servicios.nucleos().endpoints().buscar());
        assertEquals("http://172.24.36.4:7000", servicios.deudas().baseUrl());
        assertEquals("/api/deudas/{carnetIdentidad}", servicios.deudas().endpoints().consultar());
        assertEquals("/api/impuestos", servicios.deudas().endpoints().impuestos());
    }

    @Test
    void placeholdersSeAnadenSiFaltan() {
        ApiProperties.Personas.Endpoints endpoints =
                new ApiProperties.Personas.Endpoints("/api/personas", "api/personas/", "/api/personas", null, null);
        assertEquals("/api/personas/{ciPadre}/nacido", endpoints.registrarNacido());
        assertEquals("/api/personas", endpoints.listar());
        assertEquals("/api/personas/{ci}", endpoints.obtener());
    }

    @Test
    void xRoadActivoExigeClienteValido() {
        assertThrows(IllegalArgumentException.class, () -> new ApiProperties.XRoad(true, "", null));
        assertThrows(IllegalArgumentException.class, () -> new ApiProperties.XRoad(true, "solo/tres", null));
        ApiProperties.XRoad ok = new ApiProperties.XRoad(true, "INSTANCIA/COM/4321/GD", " CU123 ");
        assertEquals("INSTANCIA/COM/4321/GD", ok.client());
        assertEquals("CU123", ok.userId());
    }

    @Test
    void tlsAutoaceptarYTruststoreSonAlternativas() {
        assertThrows(IllegalArgumentException.class, () -> new ApiProperties.Tls(
                true, "truststore.p12", "", null, null, null, null));
        ApiProperties.Tls tls = new ApiProperties.Tls(false, "", null, null, "", null, null);
        assertEquals("PKCS12", tls.trustStoreType());
        assertEquals("PKCS12", tls.keyStoreType());
    }
}
