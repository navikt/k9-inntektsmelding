package no.nav.familie.inntektsmelding.integrasjoner.aareg;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class ArbeidsforholdDtoTest {

    private static final String ORGNR = "999999999";
    private static final LocalDate DATO = LocalDate.of(2024, 6, 1);

    @ParameterizedTest
    @MethodSource("aktiveArbeidsforhold")
    void er_aktiv_i_bedriften_på_dato(ArbeidsforholdDto arbeidsforhold) {
        assertThat(arbeidsforhold.erAktivIBedriftPåDato(ORGNR, DATO)).isTrue();
    }

    private static Stream<ArbeidsforholdDto> aktiveArbeidsforhold() {
        return Stream.of(
            new ArbeidsforholdDto(ORGNR, new ArbeidsforholdDto.Ansettelsesperiode(DATO, null)),
            new ArbeidsforholdDto(ORGNR, new ArbeidsforholdDto.Ansettelsesperiode(DATO.minusYears(1), DATO)),
            new ArbeidsforholdDto(ORGNR, new ArbeidsforholdDto.Ansettelsesperiode(DATO, DATO)));
    }

    @ParameterizedTest
    @MethodSource("ikkeAktiveArbeidsforhold")
    void er_ikke_aktiv_i_bedriften_på_dato(ArbeidsforholdDto arbeidsforhold) {
        assertThat(arbeidsforhold.erAktivIBedriftPåDato(ORGNR, DATO)).isFalse();
    }

    private static Stream<ArbeidsforholdDto> ikkeAktiveArbeidsforhold() {
        return Stream.of(
            new ArbeidsforholdDto("888888888", new ArbeidsforholdDto.Ansettelsesperiode(DATO, null)),
            new ArbeidsforholdDto(ORGNR, new ArbeidsforholdDto.Ansettelsesperiode(DATO.minusYears(1), DATO.minusDays(1))),
            new ArbeidsforholdDto(ORGNR, new ArbeidsforholdDto.Ansettelsesperiode(DATO.plusDays(1), null)),
            new ArbeidsforholdDto(ORGNR, null),
            new ArbeidsforholdDto(ORGNR, new ArbeidsforholdDto.Ansettelsesperiode(null, null)),
            new ArbeidsforholdDto(null, new ArbeidsforholdDto.Ansettelsesperiode(DATO, null)));
    }

}
