package cu.datys.perfil.cliente.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ApiPropertiesTest {

    @Test
    void endpointsConDefectoYNormalizacion() {
        ApiProperties.Endpoints endpoints = new ApiProperties.Endpoints("api/health/", "api/perfil/");
        assertEquals("/api/health", endpoints.health());
        assertEquals("/api/perfil", endpoints.perfil());
        ApiProperties.Endpoints defecto = new ApiProperties.Endpoints(null, null);
        assertEquals("/api/health", defecto.health());
        assertEquals("/api/perfil", defecto.perfil());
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
