package cu.datys.perfil.cliente.dto;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Petición genérica de la consola para invocar una operación del servicio
 * destino mientras no exista su espejo tipado.
 *
 * @param method método HTTP (GET, POST, PUT, PATCH, DELETE)
 * @param path   ruta relativa del servicio destino, p. ej. {@code /api/health}
 * @param body   cuerpo JSON opcional; se reenvía tal cual
 */
public record InvokeRequest(String method, String path, JsonNode body) {
}
