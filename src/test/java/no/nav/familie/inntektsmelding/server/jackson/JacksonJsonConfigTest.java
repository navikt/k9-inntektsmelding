package no.nav.familie.inntektsmelding.server.jackson;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonEnumDefaultValue;

class JacksonJsonConfigTest {

    @Test
    void skal_serialisere_og_deserialisere_felt_som_starter_med_aa() {
        var mapper = new JacksonJsonConfig().getContext(Object.class);

        var json = mapper.writeValueAsString(new ÅrDto("2026"));

        assertThat(json).isEqualTo("{\"år\":\"2026\"}");
        assertThat(mapper.readValue(json, ÅrDto.class).år()).isEqualTo("2026");
    }

    @Test
    void skal_beholde_serialiseringsformatet() {
        var mapper = new JacksonJsonConfig().getContext(Object.class);

        var json = mapper.writeValueAsString(
            new KontraktDto("Nav", Status.AKTIV, "", LocalDate.of(2026, 11, 30)));

        assertThat(json).isEqualTo("{\"navn\":\"Nav\",\"status\":\"AKTIV\",\"dato\":\"2026-11-30\"}");
        assertThat(mapper.readValue(
            "{\"navn\":\"Nav\",\"status\":\"UKJENT\",\"dato\":\"2026-11-30\",\"nyttFelt\":true}",
            KontraktDto.class).status()).isEqualTo(Status.UDEFINERT);
    }

    private record ÅrDto(String år) {
    }

    private record KontraktDto(String navn, Status status, String tom, LocalDate dato) {
    }

    private enum Status {
        @JsonEnumDefaultValue
        UDEFINERT,
        AKTIV;

        @Override
        public String toString() {
            return name().toLowerCase();
        }
    }
}
