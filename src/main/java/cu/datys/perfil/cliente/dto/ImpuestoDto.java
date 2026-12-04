package cu.datys.perfil.cliente.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Impuesto del catálogo del servicio de deudas (esquema Impuesto). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ImpuestoDto(
        Long id,
        String tipoNegocio,
        String impuesto) {
}
