package cu.datys.perfil.cliente.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDate;

/** Persona devuelta por el servicio de personas (esquema PersonaDto del OpenAPI). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PersonaDto(
        String ci,
        String nombre,
        String sexo,
        LocalDate fechaNacimiento,
        String colorPelo,
        String colorPiel,
        String provincia,
        String municipio,
        String nucleoId,
        String apellido1,
        String apellido2,
        String direccion) {
}
