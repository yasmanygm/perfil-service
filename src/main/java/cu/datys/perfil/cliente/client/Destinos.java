package cu.datys.perfil.cliente.client;

/**
 * URLs destino fijadas por petición (consola), una por servicio integrado.
 * Un valor vacío significa "usa la URL del archivo de configuración".
 */
public record Destinos(String personas, String nucleos, String deudas) {

    public static Destinos ninguno() {
        return new Destinos(null, null, null);
    }

    public String para(ServicioDestino servicio) {
        return switch (servicio) {
            case PERSONAS -> personas;
            case NUCLEOS -> nucleos;
            case DEUDAS -> deudas;
        };
    }
}
