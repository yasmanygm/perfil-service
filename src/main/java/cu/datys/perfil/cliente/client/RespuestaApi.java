package cu.datys.perfil.cliente.client;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

/** Respuesta del servicio destino conservando estado, cuerpo y cabeceras. */
public record RespuestaApi<T>(int status, T cuerpo, HttpHeaders cabeceras) {

    public static <T> RespuestaApi<T> de(ResponseEntity<T> entidad) {
        return new RespuestaApi<>(entidad.getStatusCode().value(), entidad.getBody(), entidad.getHeaders());
    }

    public String cabecera(String nombre) {
        return cabeceras == null ? null : cabeceras.getFirst(nombre);
    }

    public boolean esExitosa() {
        return status >= 200 && status < 300;
    }
}
