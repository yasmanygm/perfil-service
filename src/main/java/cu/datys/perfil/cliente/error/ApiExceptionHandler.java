package cu.datys.perfil.cliente.error;

import cu.datys.perfil.cliente.client.PerfilApiClient;
import cu.datys.perfil.cliente.controller.PerfilController;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Traduce los fallos locales a respuestas claras para la consola: destino
 * no disponible = 502; petición inválida (URL, método o ruta) = 400. Los
 * errores HTTP del destino no pasan por aquí: el cliente los propaga con
 * su estado y cuerpo originales.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(ApiNoDisponibleException.class)
    public ResponseEntity<Map<String, Object>> noDisponible(ApiNoDisponibleException ex,
                                                            HttpServletRequest request) {
        Map<String, Object> body = error(ex.getMessage(), 502, ex.getTarget());
        return conCabeceras(ResponseEntity.status(HttpStatus.BAD_GATEWAY), request).body(body);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> invalida(IllegalArgumentException ex,
                                                        HttpServletRequest request) {
        Map<String, Object> body = error(ex.getMessage(), 400, null);
        return conCabeceras(ResponseEntity.status(HttpStatus.BAD_REQUEST), request).body(body);
    }

    private ResponseEntity.BodyBuilder conCabeceras(ResponseEntity.BodyBuilder builder,
                                                    HttpServletRequest request) {
        Object url = request.getAttribute(PerfilController.UPSTREAM_URL_ATTRIBUTE);
        if (url instanceof String texto && !texto.isBlank()) {
            builder.header(PerfilController.UPSTREAM_HEADER, texto);
        }
        Object id = request.getAttribute(PerfilController.XROAD_ID_ATTRIBUTE);
        if (id instanceof String texto && !texto.isBlank()) {
            builder.header(PerfilApiClient.XROAD_ID_HEADER, texto);
        }
        return builder;
    }

    private Map<String, Object> error(String message, int status, String detail) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", message);
        body.put("status", status);
        if (detail != null && !detail.isBlank()) {
            body.put("target", detail);
        }
        return body;
    }
}
