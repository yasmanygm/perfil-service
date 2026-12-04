package cu.datys.perfil.cliente.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Configuración de perfil-service (prefijo {@code perfil.api}).
 *
 * <p>La integración usa solo tres endpoints documentados: <b>personas</b>
 * (obtener la persona por CI, fuente principal), <b>núcleos</b> (buscar el
 * núcleo con el {@code nucleoId} de la persona) y <b>deudas</b> (consultar
 * con el CI). Cada servicio tiene su URL base y su ruta configurable en
 * {@code perfil-service.yml}; en modo X-Road cada base pasa a ser la URL
 * {@code /r1/...} de su servicio en el SS consumidor.
 */
@ConfigurationProperties(prefix = "perfil.api")
public record ApiProperties(
        Servicios servicios,
        Duration connectTimeout,
        Duration readTimeout,
        XRoad xRoad,
        Tls tls) {

    public ApiProperties {
        if (servicios == null) {
            servicios = new Servicios(null, null, null);
        }
        if (connectTimeout == null) {
            connectTimeout = Duration.ofSeconds(5);
        }
        if (readTimeout == null) {
            readTimeout = Duration.ofSeconds(15);
        }
        if (xRoad == null) {
            xRoad = new XRoad(false, "", "");
        }
        if (tls == null) {
            tls = new Tls(false, "", "", "PKCS12", "", "", "PKCS12");
        }
    }

    public record Servicios(Personas personas, Nucleos nucleos, Deudas deudas) {
        public Servicios {
            if (personas == null) {
                personas = new Personas(null, null);
            }
            if (nucleos == null) {
                nucleos = new Nucleos(null, null);
            }
            if (deudas == null) {
                deudas = new Deudas(null, null);
            }
        }
    }

    public record Personas(String baseUrl, Endpoints endpoints) {
        public Personas {
            baseUrl = conDefecto(baseUrl, "http://172.24.36.4:8083");
            if (endpoints == null) {
                endpoints = new Endpoints(null);
            }
        }

        public record Endpoints(String obtener) {
            public Endpoints {
                obtener = conPlaceholder(obtener, "/api/personas/{ci}", "{ci}");
            }
        }
    }

    public record Nucleos(String baseUrl, Endpoints endpoints) {
        public Nucleos {
            baseUrl = conDefecto(baseUrl, "http://172.24.36.4:8085");
            if (endpoints == null) {
                endpoints = new Endpoints(null);
            }
        }

        public record Endpoints(String buscar) {
            public Endpoints {
                buscar = conPlaceholder(buscar, "/api/nucleos/{nucleoId}", "{nucleoId}");
            }
        }
    }

    public record Deudas(String baseUrl, Endpoints endpoints) {
        public Deudas {
            baseUrl = conDefecto(baseUrl, "http://172.24.36.4:7000");
            if (endpoints == null) {
                endpoints = new Endpoints(null);
            }
        }

        public record Endpoints(String consultar) {
            public Endpoints {
                consultar = conPlaceholder(consultar, "/api/deudas/{carnetIdentidad}", "{carnetIdentidad}");
            }
        }
    }

    /** Modo X-Road: cliente que firma las llamadas y usuario operador por defecto. */
    public record XRoad(boolean enabled, String client, String userId) {
        public XRoad {
            client = client == null ? "" : client.trim();
            userId = userId == null ? "" : userId.trim();
            if (enabled && !esClienteValido(client)) {
                throw new IllegalArgumentException(
                        "perfil.api.x-road.client no es válido: '" + client + "'. "
                                + "Debe tener el formato instancia/clase/código[/subsistema] "
                                + "(p. ej. INSTANCIA/COM/4321/GD). Sin un cliente válido el servicio no arranca en modo X-Road.");
            }
        }

        static boolean esClienteValido(String client) {
            if (client == null || client.isBlank()) {
                return false;
            }
            String[] partes = client.split("/");
            if (partes.length != 3 && partes.length != 4) {
                return false;
            }
            for (String parte : partes) {
                if (parte.isBlank()) {
                    return false;
                }
            }
            return true;
        }
    }

    /** TLS hacia los servicios destino (HttpClient del JDK). */
    public record Tls(boolean autoAcceptCertificates,
                      String trustStore, String trustStorePassword, String trustStoreType,
                      String keyStore, String keyStorePassword, String keyStoreType) {
        public Tls {
            trustStore = vacioSiNulo(trustStore);
            trustStorePassword = vacioSiNulo(trustStorePassword);
            trustStoreType = tipoAlmacen(trustStoreType);
            keyStore = vacioSiNulo(keyStore);
            keyStorePassword = vacioSiNulo(keyStorePassword);
            keyStoreType = tipoAlmacen(keyStoreType);
            if (autoAcceptCertificates && trustStore != null) {
                throw new IllegalArgumentException(
                        "perfil.api.tls.auto-accept-certificates=true es incompatible con un trust-store: "
                                + "autoaceptar ya confía en cualquier certificado. Elige una de las dos opciones.");
            }
        }
    }

    static String conDefecto(String valor, String defecto) {
        if (valor == null || valor.isBlank()) {
            return defecto;
        }
        String limpio = valor.trim();
        if (!limpio.startsWith("http")) {
            if (!limpio.startsWith("/")) {
                limpio = "/" + limpio;
            }
            while (limpio.endsWith("/") && limpio.length() > 1) {
                limpio = limpio.substring(0, limpio.length() - 1);
            }
        }
        return limpio;
    }

    static String conPlaceholder(String valor, String defecto, String placeholder) {
        String ruta = conDefecto(valor, defecto);
        if (!ruta.contains(placeholder)) {
            String sufijo = defecto.substring(defecto.indexOf(placeholder));
            ruta = ruta + "/" + sufijo;
        }
        return ruta;
    }

    static String vacioSiNulo(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    /** Tipo de almacén TLS (PKCS12 por defecto); no es una ruta, no lleva «/». */
    static String tipoAlmacen(String valor) {
        return valor == null || valor.isBlank() ? "PKCS12" : valor.trim();
    }
}
