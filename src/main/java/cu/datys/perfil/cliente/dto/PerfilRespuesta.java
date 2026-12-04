package cu.datys.perfil.cliente.dto;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

/**
 * Perfil integrado que devuelve {@code GET /api/perfil/{ci}}.
 *
 * <p>La persona es la fuente principal (si no existe, se propaga el error de
 * personas). El núcleo se integra con el {@code nucleoId} de la persona y las
 * deudas con su CI; si alguna de esas fuentes falla, el perfil se devuelve
 * parcial con el aviso correspondiente en {@code avisos} y el detalle en
 * {@code fuentes}.
 */
public record PerfilRespuesta(
        String ci,
        PersonaDto persona,
        NucleoDto nucleo,
        JsonNode deudas,
        List<ImpuestoDto> impuestos,
        Resumen resumen,
        Map<String, Fuente> fuentes,
        List<String> avisos) {

    /** Resumen rápido para la consola. */
    public record Resumen(
            String nombreCompleto,
            String nucleoId,
            boolean tieneNucleo,
            Integer miembrosNucleo,
            String dietaBase,
            String estadoDeudas,
            Integer registrosDeuda) {
    }

    /** Estado de cada servicio consultado para armar el perfil. */
    public record Fuente(String estado, Integer httpStatus, String url, String detalle) {
    }
}
