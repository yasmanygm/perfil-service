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
        assertEquals("http://172.24.36.4:8085", servicios.nucleos().baseUrl());
        assertEquals("/api/nucleos/{nucleoId}", servicios.nucleos().endpoints().buscar());
        assertEquals("http://172.24.36.4:7000", servicios.deudas().baseUrl());
        assertEquals("/api/deudas/{carnetIdentidad}", servicios.deudas().endpoints().consultar());
    }

    @Test
    void placeholdersSeAnadenSiFaltan() {
        ApiProperties.Personas.Endpoints personas = new ApiProperties.Personas.Endpoints("/api/personas");
        assertEquals("/api/personas/{ci}", personas.obtener());
        ApiProperties.Nucleos.Endpoints nucleos = new ApiProperties.Nucleos.Endpoints("api/nucleos/");
        assertEquals("/api/nucleos/{nucleoId}", nucleos.buscar());
        ApiProperties.Deudas.Endpoints deudas = new ApiProperties.Deudas.Endpoints(null);
        assertEquals("/api/deudas/{carnetIdentidad}", deudas.consultar());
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
