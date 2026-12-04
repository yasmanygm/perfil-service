package cu.datys.perfil.cliente.dto;

import com.fasterxml.jackson.databind.JsonNode;

/** Petición del invocador genérico de diagnóstico: servicio + método + ruta + cuerpo. */
public record InvokeRequest(String servicio, String method, String path, JsonNode body) {
}
