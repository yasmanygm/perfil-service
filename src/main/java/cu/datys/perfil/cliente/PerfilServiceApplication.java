package cu.datys.perfil.cliente;

import cu.datys.perfil.cliente.config.ApiProperties;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import java.util.Map;

/**
 * App web cliente del servicio de perfil publicado por X-Road.
 *
 * <p>Sirve una consola web en {@code /} y un cliente genérico
 * ({@code POST /api/invoke}) para probar operaciones del servicio destino
 * mientras se cierra su OpenAPI. Cuando llegue la especificación, el
 * invocador genérico se sustituye por endpoints espejo tipados, como en
 * inscripciones-cliente y estadisticas-cliente.
 *
 * <p>La configuración de despliegue se toma de un archivo externo
 * {@code perfil-service.yml} junto al JAR (o en {@code ./config/}), no de
 * una lista larga de parámetros del comando java. Los parámetros del
 * comando siguen pudiendo sobrescribir valores puntuales si se pasan.
 */
@SpringBootApplication
@EnableConfigurationProperties(ApiProperties.class)
public class PerfilServiceApplication {

    public static void main(String[] args) {
        new SpringApplicationBuilder(PerfilServiceApplication.class)
                .properties(Map.of(
                        "spring.config.additional-location",
                        "optional:file:./perfil-service.yml,optional:file:./config/perfil-service.yml"))
                .run(args);
    }
}
