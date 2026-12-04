package cu.datys.perfil.cliente.dto;

import java.util.Map;

/** Configuración efectiva que devuelve GET /api/config (sin contraseñas). */
public record ConfiguracionRespuesta(
        String version,
        Map<String, Servicio> servicios,
        String connectTimeout,
        String readTimeout,
        XRoad xRoad,
        Tls tls) {

    public record Servicio(String baseUrl, Map<String, String> endpoints) {
    }

    public record XRoad(boolean enabled, String client, String userId) {
    }

    public record Tls(boolean autoAcceptCertificates,
                      boolean trustStoreConfigured, String trustStoreType,
                      boolean keyStoreConfigured, String keyStoreType) {
    }
}
