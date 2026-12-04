package cu.datys.perfil.cliente;

import cu.datys.perfil.cliente.config.ApiProperties;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import java.util.Map;

/**
 * App web cliente del servicio de perfil publicado por X-Road.
 *
 * <p>La web consulta un perfil por CI e integra inicialmente tres
 * servicios: personas (perfil base), núcleos (con el {@code nucleoId} de la
 * persona) y deudas (con el CI). También espeja las operaciones de los tres
 * servicios para probarlas desde la consola.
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
