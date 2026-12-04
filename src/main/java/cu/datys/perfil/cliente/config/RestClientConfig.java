package cu.datys.perfil.cliente.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import javax.net.ssl.SSLParameters;
import java.net.http.HttpClient;

@Configuration
public class RestClientConfig {

    private static final Logger log = LoggerFactory.getLogger(RestClientConfig.class);

    /**
     * Builder de RestClient con timeouts y TLS configurados. La URL base se
     * fija en cada llamada porque la consola puede cambiar el destino sin
     * reiniciar el servicio.
     */
    @Bean
    RestClient.Builder restClientBuilder(ApiProperties properties) {
        ApiProperties.Tls tls = properties.tls();
        HttpClient.Builder http = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .sslContext(TlsSupport.crearContexto(tls));
        SSLParameters parametros = TlsSupport.parametros(tls);
        if (parametros != null) {
            http.sslParameters(parametros);
        }
        if (tls.autoAcceptCertificates()) {
            log.warn("TLS inseguro: autoaceptando certificados del servidor "
                    + "(--perfil.api.tls.auto-accept-certificates=true). "
                    + "Solo para laboratorio; en producción usa truststore.");
        } else if (tls.trustStore() != null) {
            log.info("TLS: validando el servidor con el truststore {} ({})",
                    tls.trustStore(), tls.trustStoreType());
        }
        if (tls.keyStore() != null) {
            log.info("TLS: certificado cliente (mTLS) desde el keystore {} ({})",
                    tls.keyStore(), tls.keyStoreType());
        }
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http.build());
        factory.setReadTimeout(properties.readTimeout());
        return RestClient.builder().requestFactory(factory);
    }
}
