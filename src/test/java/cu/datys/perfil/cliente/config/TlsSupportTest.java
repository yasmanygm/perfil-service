package cu.datys.perfil.cliente.config;

import org.junit.jupiter.api.Test;

import javax.net.ssl.SSLParameters;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TlsSupportTest {

    @Test
    void autoaceptarDesactivaVerificacionDeHostname() {
        ApiProperties.Tls tls = new ApiProperties.Tls(true, null, null, null, null, null, null);
        SSLParameters parametros = TlsSupport.parametros(tls);
        assertNull(parametros.getEndpointIdentificationAlgorithm());
        assertEquals(0, TlsSupport.trustAll().getAcceptedIssuers().length);
    }

    @Test
    void sinAutoaceptarUsaParametrosDeLaJvm() {
        ApiProperties.Tls tls = new ApiProperties.Tls(false, null, null, null, null, null, null);
        assertNull(TlsSupport.parametros(tls));
    }
}
