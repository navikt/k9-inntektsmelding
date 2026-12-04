package no.nav.familie.inntektsmelding.imapi.inntektsmelding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import no.nav.familie.inntektsmelding.forespørsel.modell.ForespørselEntitet;
import no.nav.familie.inntektsmelding.forespørsel.tjenester.ForespørselBehandlingTjeneste;
import no.nav.familie.inntektsmelding.imdialog.modell.InntektsmeldingEntitet;
import no.nav.familie.inntektsmelding.imdialog.modell.InntektsmeldingRepository;
import no.nav.familie.inntektsmelding.integrasjoner.person.PersonTjeneste;
import no.nav.familie.inntektsmelding.koder.ForespørselType;
import no.nav.familie.inntektsmelding.koder.InntektsmeldingType;
import no.nav.familie.inntektsmelding.koder.Ytelsetype;
import no.nav.familie.inntektsmelding.typer.entitet.AktørIdEntitet;
import no.nav.k9.inntektsmelding.felles.OrganisasjonsnummerDto;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.HentInntektsmeldingerRequest;

@ExtendWith(MockitoExtension.class)
class InntektsmeldingApiTjenesteTest {
    private static final String ORGNR = "999999999";
    private static final LocalDate STARTDATO = LocalDate.of(2024, 1, 1);
    private static final AktørIdEntitet AKTØR_ID = new AktørIdEntitet("1234567890123");

    @Mock
    private InntektsmeldingRepository inntektsmeldingRepository;
    @Mock
    private ForespørselBehandlingTjeneste forespørselBehandlingTjeneste;
    @Mock
    private PersonTjeneste personTjeneste;

    private InntektsmeldingApiTjeneste tjeneste;

    @BeforeEach
    void setUp() {
        tjeneste = new InntektsmeldingApiTjeneste(inntektsmeldingRepository, forespørselBehandlingTjeneste, personTjeneste);
    }

    @ParameterizedTest
    @EnumSource(value = ForespørselType.class, names = {"ARBEIDSGIVERINITIERT_NYANSATT", "ARBEIDSGIVERINITIERT_UREGISTRERT"})
    void skal_ikke_returnere_inntektsmelding_på_arbeidsgiverinitiert_forespørsel(ForespørselType forespørselType) {
        var inntektsmeldingUuid = UUID.randomUUID();
        var inntektsmelding = lagInntektsmelding(lagForespørsel(forespørselType));
        when(inntektsmeldingRepository.hentInntektsmeldingForUuid(inntektsmeldingUuid)).thenReturn(Optional.of(inntektsmelding));

        var resultat = tjeneste.hentInntektsmelding(inntektsmeldingUuid);

        assertThat(resultat).isEmpty();
        verifyNoInteractions(personTjeneste);
    }

    @ParameterizedTest
    @EnumSource(value = ForespørselType.class, names = {"ARBEIDSGIVERINITIERT_NYANSATT", "ARBEIDSGIVERINITIERT_UREGISTRERT"})
    void skal_returnere_tom_liste_for_arbeidsgiverinitiert_forespørsel(ForespørselType forespørselType) {
        var forespørselUuid = UUID.randomUUID();
        var forespørsel = lagForespørsel(forespørselType);
        when(forespørselBehandlingTjeneste.hentForespørsel(forespørselUuid)).thenReturn(Optional.of(forespørsel));

        var resultat = tjeneste.hentInntektsmeldinger(lagRequest(forespørselUuid));

        assertThat(resultat).isEmpty();
        verifyNoInteractions(personTjeneste);
    }

    @Test
    void skal_ekskludere_arbeidsgiverinitierte_forespørsler_ved_henting_fra_filter() {
        when(inntektsmeldingRepository.hentInntektsmeldingerFraFilter(ORGNR, null, null, null, null, null,
            ForespørselType.ARBEIDSGIVERINITIERTE)).thenReturn(List.of());

        var resultat = tjeneste.hentInntektsmeldinger(lagRequest(null));

        assertThat(resultat).isEmpty();
        verify(inntektsmeldingRepository).hentInntektsmeldingerFraFilter(ORGNR, null, null, null, null, null,
            ForespørselType.ARBEIDSGIVERINITIERTE);
    }

    private static HentInntektsmeldingerRequest lagRequest(UUID forespørselUuid) {
        return new HentInntektsmeldingerRequest(new OrganisasjonsnummerDto(ORGNR), null, null, forespørselUuid, null, null, null, null);
    }

    private static ForespørselEntitet lagForespørsel(ForespørselType forespørselType) {
        return ForespørselEntitet.builder()
            .medOrganisasjonsnummer(ORGNR)
            .medSkjæringstidspunkt(STARTDATO)
            .medAktørId(AKTØR_ID)
            .medYtelseType(Ytelsetype.PLEIEPENGER_SYKT_BARN)
            .medForespørselType(forespørselType)
            .build();
    }

    private static InntektsmeldingEntitet lagInntektsmelding(ForespørselEntitet forespørsel) {
        return InntektsmeldingEntitet.builder()
            .medAktørId(AKTØR_ID)
            .medYtelsetype(Ytelsetype.PLEIEPENGER_SYKT_BARN)
            .medMånedInntekt(BigDecimal.valueOf(4000))
            .medStartDato(STARTDATO)
            .medArbeidsgiverIdent(ORGNR)
            .medInntektsmeldingType(InntektsmeldingType.ORDINÆR)
            .medForespørsel(forespørsel)
            .build();
    }
}
