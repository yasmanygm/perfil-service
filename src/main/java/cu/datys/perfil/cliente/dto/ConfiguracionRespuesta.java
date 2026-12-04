package cu.datys.perfil.cliente.dto;

/**
 * Configuración efectiva del servicio, tras aplicar los parámetros del
 * comando java sobre {@code application.yml}. Las contraseñas TLS nunca se
 * incluyen.
 */
public record ConfiguracionRespuesta(
        String version,
        String baseUrl,
        Endpoints endpoints,
        String connectTimeout,
        String readTimeout,
        XRoad xRoad,
        Tls tls) {

    /** Rutas visibles para la consola: health destino, base de perfil e invocador local. */
    public record Endpoints(String health, String perfil, String invoke) {
    }

    /** Modo X-Road efectivo. */
    public record XRoad(boolean enabled, String client, String userId) {
    }

    /** TLS efectivo, sin contraseñas. */
    public record Tls(boolean autoAcceptCertificates,
                      boolean trustStoreConfigured, String trustStoreType,
                      boolean keyStoreConfigured, String keyStoreType) {
    }
}
