package cu.datys.perfil.cliente.client;

/** Servicios destino que integra perfil-service. */
public enum ServicioDestino {
    PERSONAS("personas"),
    NUCLEOS("nucleos"),
    DEUDAS("deudas");

    private final String id;

    ServicioDestino(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static ServicioDestino desde(String texto) {
        if (texto == null || texto.isBlank()) {
            return PERSONAS;
        }
        for (ServicioDestino servicio : values()) {
            if (servicio.id.equalsIgnoreCase(texto.trim()) || servicio.name().equalsIgnoreCase(texto.trim())) {
                return servicio;
            }
        }
        throw new IllegalArgumentException("Servicio no válido: " + texto + " (personas, nucleos o deudas)");
    }
}
