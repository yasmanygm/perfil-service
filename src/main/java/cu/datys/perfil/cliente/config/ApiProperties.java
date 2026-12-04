package cu.datys.perfil.cliente.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.Arrays;

/**
 * Configuración del servicio destino que consume esta app web.
 *
 * <p>Todo se cambia con parámetros del comando java sobre los valores por
 * defecto de {@code application.yml}: URL base, ruta de health, modo X-Road
 * y TLS hacia el destino. Cuando el nuevo servicio tenga OpenAPI, aquí se
 * añaden sus endpoints espejo con el mismo patrón de los proyectos
 * anteriores.
 */
@ConfigurationProperties(prefix = "perfil.api")
public record ApiProperties(String baseUrl, Duration connectTimeout, Duration readTimeout,
                            Endpoints endpoints, XRoad xRoad, Tls tls) {

    /** Rutas configurables del servicio destino. */
    public record Endpoints(String health, String perfil) {

        public Endpoints {
            health = conDefecto(health, "/api/health");
            perfil = conDefecto(perfil, "/api/perfil");
        }

        private static String conDefecto(String valor, String defecto) {
            if (valor == null || valor.isBlank()) {
                return defecto;
            }
            String ruta = valor.trim();
            if (!ruta.startsWith("/")) {
                ruta = "/" + ruta;
            }
            while (ruta.endsWith("/") && ruta.length() > 1) {
                ruta = ruta.substring(0, ruta.length() - 1);
            }
            return ruta;
        }
    }

    /**
     * Modo X-Road. Con {@code enabled=true} cada llamada lleva
     * {@code X-Road-Client}, {@code X-Road-Id} y {@code X-Road-UserId} si hay
     * usuario. El cliente es {@code instancia/clase/código[/subsistema]}.
     */
    public record XRoad(boolean enabled, String client, String userId) {

        public XRoad {
            client = client == null ? "" : client.trim();
            userId = userId == null ? "" : userId.trim();
            if (enabled) {
                validarCliente(client);
            }
        }

        private static void validarCliente(String client) {
            String[] partes = client.split("/", -1);
            boolean valido = (partes.length == 3 || partes.length == 4)
                    && Arrays.stream(partes).allMatch(p -> p.matches("[A-Za-z0-9._-]+"));
            if (!valido) {
                throw new IllegalArgumentException(
                        "X-Road activo pero --perfil.api.x-road.client no es válido: '"
                                + client + "' (formato instancia/clase/código[/subsistema], "
                                + "p. ej. INSTANCIA/COM/4321/GD)");
            }
        }
    }

    /**
     * TLS hacia el destino. Autoaceptar certificados es alternativa al
     * truststore; el keystore presenta el certificado cliente (mTLS).
     */
    public record Tls(boolean autoAcceptCertificates,
                      String trustStore, String trustStorePassword, String trustStoreType,
                      String keyStore, String keyStorePassword, String keyStoreType) {

        public Tls {
            trustStore = vacioANulo(trustStore);
            keyStore = vacioANulo(keyStore);
            trustStorePassword = trustStorePassword == null ? "" : trustStorePassword;
            keyStorePassword = keyStorePassword == null ? "" : keyStorePassword;
            trustStoreType = tipo(trustStoreType);
            keyStoreType = tipo(keyStoreType);
            if (autoAcceptCertificates && trustStore != null) {
                throw new IllegalArgumentException(
                        "--perfil.api.tls.auto-accept-certificates=true y "
                                + "--perfil.api.tls.trust-store son alternativas: "
                                + "autoaceptar no valida contra ningún truststore. Elige una.");
            }
        }

        private static String vacioANulo(String valor) {
            return valor == null || valor.isBlank() ? null : valor.trim();
        }

        private static String tipo(String valor) {
            return valor == null || valor.isBlank() ? "PKCS12" : valor.trim();
        }
    }

    public ApiProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "http://localhost:8081";
        }
        if (connectTimeout == null) {
            connectTimeout = Duration.ofSeconds(5);
        }
        if (readTimeout == null) {
            readTimeout = Duration.ofSeconds(15);
        }
        if (endpoints == null) {
            endpoints = new Endpoints(null, null);
        }
        if (xRoad == null) {
            xRoad = new XRoad(false, null, null);
        }
        if (tls == null) {
            tls = new Tls(false, null, null, null, null, null, null);
        }
    }
}
