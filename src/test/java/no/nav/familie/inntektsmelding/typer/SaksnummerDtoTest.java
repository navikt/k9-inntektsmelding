package no.nav.familie.inntektsmelding.typer;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import no.nav.familie.inntektsmelding.server.jackson.JacksonJsonConfig;
import no.nav.familie.inntektsmelding.typer.dto.SaksnummerDto;

class SaksnummerDtoTest {

    @Test
    void serdes_test() {
        var expectedSaksnummer = "123456789";
        var saksnummerDto = new SaksnummerDto(expectedSaksnummer);

        var mapper = new JacksonJsonConfig().getContext(SaksnummerDto.class);
        var ser = mapper.writeValueAsString(saksnummerDto);
        var des = mapper.readValue(ser, SaksnummerDto.class);

        assertThat(ser).contains(expectedSaksnummer);
        assertThat(des).isEqualTo(saksnummerDto);
        assertThat(des.saksnr()).isEqualTo(expectedSaksnummer);
    }
}
