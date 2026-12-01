package no.nav.familie.inntektsmelding.refusjonomsorgsdager.tjenester;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import no.nav.familie.inntektsmelding.integrasjoner.aareg.AaregRestKlient;
import no.nav.familie.inntektsmelding.integrasjoner.aareg.ArbeidsforholdTjeneste;
import no.nav.familie.inntektsmelding.integrasjoner.aareg.dto.AnsettelsesperiodeDto;
import no.nav.familie.inntektsmelding.integrasjoner.aareg.dto.ArbeidsforholdDto;
import no.nav.familie.inntektsmelding.integrasjoner.aareg.dto.OpplysningspliktigArbeidsgiverDto;
import no.nav.familie.inntektsmelding.integrasjoner.aareg.dto.PeriodeDto;
import no.nav.familie.inntektsmelding.integrasjoner.person.PersonIdent;

@ExtendWith(MockitoExtension.class)
class ArbeidsforholdTjenesteTest {

    @Mock
    private AaregRestKlient aaregRestKlient;

    private ArbeidsforholdTjeneste arbeidsforholdTjeneste;

    private static final PersonIdent PERSON_IDENT = PersonIdent.fra("12345678901");

    @BeforeEach
    void setUp() {
        arbeidsforholdTjeneste = new ArbeidsforholdTjeneste(aaregRestKlient);
    }

    @Test
    void skalReturnereTomListeNårAaregReturnerNull() {
        var nå = LocalDate.now();
        when(aaregRestKlient.finnArbeidsforholdForArbeidstaker(PERSON_IDENT.getIdent(), nå, nå))
            .thenReturn(null);

        var resultat = arbeidsforholdTjeneste.hentArbeidsforhold(PERSON_IDENT, nå, nå);

        assertThat(resultat).isEmpty();
    }

    @Test
    void skalReturnereTomListeNårAaregReturnerTomListe() {
        var nå = LocalDate.now();
        when(aaregRestKlient.finnArbeidsforholdForArbeidstaker(PERSON_IDENT.getIdent(), nå, nå))
            .thenReturn(Collections.emptyList());

        var resultat = arbeidsforholdTjeneste.hentArbeidsforhold(PERSON_IDENT, nå, nå);

        assertThat(resultat).isEmpty();
    }

    @Test
    void skalMappeArbeidsforholdKorrekt() {
        var arbeidsforhold = new ArbeidsforholdDto(
            "abc123",
            123L,
            new OpplysningspliktigArbeidsgiverDto(
                OpplysningspliktigArbeidsgiverDto.Type.ORGANISASJON,
                "999999999",
                "000000000",
                "Arbeidsgiver AS"
            ),
            null,
            null,
            null,
            "type"
        );

        var nå = LocalDate.now();

        when(aaregRestKlient.finnArbeidsforholdForArbeidstaker(PERSON_IDENT.getIdent(), nå, nå))
            .thenReturn(List.of(arbeidsforhold));

        var resultat = arbeidsforholdTjeneste.hentArbeidsforhold(PERSON_IDENT, nå, nå);

        assertThat(resultat)
            .hasSize(1)
            .first()
            .satisfies(dto -> {
                assertThat(dto.organisasjonsnummer()).isEqualTo("999999999");
            });
    }

    @Test
    void skalMappeFlereArbeidsforholdKorrekt() {
        var arbeidsforhold1 = new ArbeidsforholdDto(
            "arbeidsforhold id 1",
            123L,
            new OpplysningspliktigArbeidsgiverDto(
                OpplysningspliktigArbeidsgiverDto.Type.ORGANISASJON,
                "000000001",
                "100000001",
                "Eino Arbeidsgiver AS"
            ),
            null,
            null,
            null,
            "type"
        );

        var arbeidsforhold2 = new ArbeidsforholdDto(
            "arbeidsforhold id 2",
            123L,
            new OpplysningspliktigArbeidsgiverDto(
                OpplysningspliktigArbeidsgiverDto.Type.ORGANISASJON,
                "000000002",
                "100000002",
                "André Arbeidsgiver AS"
            ),
            null,
            null,
            null,
            "type"
        );
        var nå = LocalDate.now();


        when(aaregRestKlient.finnArbeidsforholdForArbeidstaker(PERSON_IDENT.getIdent(), nå, nå))
            .thenReturn(List.of(arbeidsforhold1, arbeidsforhold2));

        var resultat = arbeidsforholdTjeneste.hentArbeidsforhold(PERSON_IDENT, nå, nå);

        assertThat(resultat).hasSize(2);

        assertThat(resultat.getFirst().organisasjonsnummer()).isEqualTo("000000001");
        assertThat(resultat.get(1).organisasjonsnummer()).isEqualTo("000000002");
    }

    @Test
    void skalHaAktivtArbeidsforholdNårArbeidsforholdIBedriftenErAktivtPåDato() {
        var dato = LocalDate.of(2024, 6, 1);
        when(aaregRestKlient.finnArbeidsforholdForArbeidstaker(PERSON_IDENT.getIdent(), dato, dato))
            .thenReturn(List.of(lagArbeidsforhold("999999999", dato.minusYears(1), null)));

        assertThat(arbeidsforholdTjeneste.harAktivtArbeidsforhold(PERSON_IDENT, "999999999", dato)).isTrue();
    }

    @Test
    void skalIkkeHaAktivtArbeidsforholdNårArbeidsforholdetErIAnnenBedrift() {
        var dato = LocalDate.of(2024, 6, 1);
        when(aaregRestKlient.finnArbeidsforholdForArbeidstaker(PERSON_IDENT.getIdent(), dato, dato))
            .thenReturn(List.of(lagArbeidsforhold("888888888", dato.minusYears(1), null)));

        assertThat(arbeidsforholdTjeneste.harAktivtArbeidsforhold(PERSON_IDENT, "999999999", dato)).isFalse();
    }

    @Test
    void skalIkkeHaAktivtArbeidsforholdNårAaregIkkeHarArbeidsforhold() {
        var dato = LocalDate.of(2024, 6, 1);
        when(aaregRestKlient.finnArbeidsforholdForArbeidstaker(PERSON_IDENT.getIdent(), dato, dato)).thenReturn(null);

        assertThat(arbeidsforholdTjeneste.harAktivtArbeidsforhold(PERSON_IDENT, "999999999", dato)).isFalse();
    }

    private static ArbeidsforholdDto lagArbeidsforhold(String orgnr, LocalDate fom, LocalDate tom) {
        return new ArbeidsforholdDto(
            "id",
            1L,
            new OpplysningspliktigArbeidsgiverDto(OpplysningspliktigArbeidsgiverDto.Type.ORGANISASJON, orgnr, null, "Arbeidsgiver AS"),
            new AnsettelsesperiodeDto(new PeriodeDto(fom, tom)),
            null,
            null,
            "type"
        );
    }
}
