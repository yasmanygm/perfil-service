package cu.datys.perfil.cliente.error;

/**
 * El servicio destino no respondió (conexión rechazada, tiempo agotado,
 * TLS fallido, etc.). Se traduce a 502 hacia la consola web.
 */
public class ApiNoDisponibleException extends RuntimeException {

    private final String target;

    public ApiNoDisponibleException(String target, Throwable cause) {
        super("No se pudo conectar con el servicio destino en " + target, cause);
        this.target = target;
    }

    public String getTarget() {
        return target;
    }
}
