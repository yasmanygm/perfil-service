package cu.datys.perfil.cliente.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDate;

/** Cuerpo de POST /api/personas/{ciPadre}/nacido (esquema NacidoRequest). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record NacidoRequest(
        String nombre,
        String sexo,
        String colorPelo,
        String colorPiel,
        LocalDate fechaNacimiento,
        String provincia,
        String municipio,
        String direccion,
        String apellido1,
        String apellido2,
        Integer secuencial) {
}
