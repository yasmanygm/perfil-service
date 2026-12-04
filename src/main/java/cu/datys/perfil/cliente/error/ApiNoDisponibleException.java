package cu.datys.perfil.cliente.error;

/**
 * Un servicio destino no respondió (conexión rechazada, tiempo agotado,
 * TLS fallido, etc.). Se traduce a 502 hacia la consola web.
 */
public class ApiNoDisponibleException extends RuntimeException {

    private final String servicio;
    private final String target;

    public ApiNoDisponibleException(String servicio, String target, Throwable cause) {
        super("No se pudo conectar con el servicio " + servicio + " en " + target, cause);
        this.servicio = servicio;
        this.target = target;
    }

    public String getServicio() {
        return servicio;
    }

    public String getTarget() {
        return target;
    }
}
