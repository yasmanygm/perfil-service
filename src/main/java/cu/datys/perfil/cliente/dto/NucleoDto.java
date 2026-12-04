package cu.datys.perfil.cliente.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Núcleo devuelto por el servicio de núcleos (esquema Nucleo del OpenAPI). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record NucleoDto(
        Long id,
        String nucleoId,
        String direccion,
        Integer miembros,
        String dietaBase) {
}
