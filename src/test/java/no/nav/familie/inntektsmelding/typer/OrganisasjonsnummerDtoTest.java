package no.nav.familie.inntektsmelding.typer;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import no.nav.familie.inntektsmelding.typer.dto.OrganisasjonsnummerDto;

class OrganisasjonsnummerDtoTest {

    @Test
    void masker_viser_bare_fire_siste_sifre() {
        assertThat(OrganisasjonsnummerDto.masker("896929119")).isEqualTo("*****9119");
        assertThat(new OrganisasjonsnummerDto("896929119").toString()).doesNotContain("896929119");
    }

    @Test
    void masker_tåler_ugyldige_verdier() {
        assertThat(OrganisasjonsnummerDto.masker("123")).isEqualTo("***");
        assertThat(OrganisasjonsnummerDto.masker("")).isEmpty();
        assertThat(OrganisasjonsnummerDto.masker(null)).isNull();
    }
}
