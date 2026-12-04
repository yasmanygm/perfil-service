package cu.datys.perfil.cliente.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.LocalDate;
import java.time.LocalTime;

/** Cuerpo de POST /api/nucleos/nacimiento (esquema NotificacionNacimiento). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record NotificacionNacimientoRequest(
        String ciNacido,
        String nombre,
        String sexo,
        String colorPelo,
        String colorPiel,
        LocalDate fechaNacimiento,
        String provincia,
        String municipio,
        String nucleoId,
        Integer pesoNacer,
        Integer semanasGestacion,
        LocalTime horaNacimiento,
        String tipoEmbarazo,
        Integer numeroMellizo,
        String asistidoPor,
        Integer tomo,
        Integer folio,
        String registroCivil) {
}
