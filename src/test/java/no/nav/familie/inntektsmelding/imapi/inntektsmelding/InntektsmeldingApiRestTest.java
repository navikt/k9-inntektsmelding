package no.nav.familie.inntektsmelding.imapi.inntektsmelding;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.eclipse.jetty.http.HttpStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import no.nav.familie.inntektsmelding.integrasjoner.person.PersonIdent;
import no.nav.familie.inntektsmelding.integrasjoner.person.PersonInfo;
import no.nav.familie.inntektsmelding.integrasjoner.person.PersonTjeneste;
import no.nav.familie.inntektsmelding.server.tilgangsstyring.Tilgang;
import no.nav.familie.inntektsmelding.typer.entitet.AktørIdEntitet;
import no.nav.k9.inntektsmelding.felles.AvsenderSystemDto;
import no.nav.k9.inntektsmelding.felles.FeilkodeDto;
import no.nav.k9.inntektsmelding.felles.FødselsnummerDto;
import no.nav.k9.inntektsmelding.felles.InntektsmeldingStatusDto;
import no.nav.k9.inntektsmelding.felles.KontaktpersonDto;
import no.nav.k9.inntektsmelding.felles.OmsorgspengerDto;
import no.nav.k9.inntektsmelding.felles.OrganisasjonsnummerDto;
import no.nav.k9.inntektsmelding.felles.PeriodeDto;
import no.nav.k9.inntektsmelding.felles.YtelseTypeDto;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.HentInntektsmeldingerRequest;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.HentInntektsmeldingerResponse;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.InntektsmeldingDto;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.SendInntektsmeldingRequest;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.SendInntektsmeldingResponse;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.SendRefusjonOmsorgspengerRequest;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.SendRefusjonOmsorgspengerResponse;
import no.nav.vedtak.exception.ManglerTilgangException;

@ExtendWith(MockitoExtension.class)
class InntektsmeldingApiRestTest {
    private static final String ORGNUMMER = "974760673";
    private static final String FNR = "11111111111";
    private static final AktørIdEntitet AKTØR_ID = new AktørIdEntitet("1234567890123");
    private static final PersonIdent PERSON_IDENT = new PersonIdent(FNR);
    private static final no.nav.familie.inntektsmelding.typer.dto.OrganisasjonsnummerDto ORGNR_DTO =
        new no.nav.familie.inntektsmelding.typer.dto.OrganisasjonsnummerDto(ORGNUMMER);
    private static final PersonInfo PERSON_INFO = new PersonInfo("Ola", "Kari","Nordmann", new PersonIdent("12345678901"), new AktørIdEntitet(AKTØR_ID.getAktørId()), LocalDate.of(1990, 1, 1), "99887766");

    private InntektsmeldingApiRest inntektsmeldingApiRest;
    @Mock
    private Tilgang tilgang;
    @Mock
    private InntektsmeldingApiTjeneste inntektsmeldingApiTjeneste;
    @Mock
    private InntektsmeldingApiMottakTjeneste mottakTjeneste;
    @Mock
    private PersonTjeneste personTjeneste;

    @BeforeEach
    void setUp() {
        inntektsmeldingApiRest = new InntektsmeldingApiRest(inntektsmeldingApiTjeneste, mottakTjeneste, personTjeneste, tilgang);
    }

    @Test
    void skal_hente_inntektsmelding() {
        var inntektsmeldingUuid = UUID.randomUUID();
        var forventetDto = lagInntektsmeldingDto(inntektsmeldingUuid, UUID.randomUUID());
        when(inntektsmeldingApiTjeneste.hentInntektsmelding(inntektsmeldingUuid)).thenReturn(Optional.of(forventetDto));

        var response = inntektsmeldingApiRest.hentInntektsmelding(inntektsmeldingUuid);

        assertThat(response.getStatus()).isEqualTo(HttpStatus.OK_200);
        assertThat(response.getEntity()).isEqualTo(forventetDto);
        verify(inntektsmeldingApiTjeneste).hentInntektsmelding(inntektsmeldingUuid);
    }

    @Test
    void skal_returnere_404_når_inntektsmelding_ikke_finnes() {
        var inntektsmeldingUuid = UUID.randomUUID();
        when(inntektsmeldingApiTjeneste.hentInntektsmelding(inntektsmeldingUuid)).thenReturn(Optional.empty());

        var response = inntektsmeldingApiRest.hentInntektsmelding(inntektsmeldingUuid);

        assertThat(response.getStatus()).isEqualTo(HttpStatus.NOT_FOUND_404);
    }

    @Test
    void skal_sende_inntektsmelding_ok() {
        var forespørselUuid = UUID.randomUUID();
        var inntektsmeldingUuid = UUID.randomUUID();
        var request = lagSendInntektsmeldingRequest(forespørselUuid);
        var forventetSvar = new SendInntektsmeldingResponse(true, inntektsmeldingUuid, null);

        gittArbeidsforholdIBedriften(request.startdato());
        when(personTjeneste.hentPersonFraIdent(PERSON_IDENT)).thenReturn(PERSON_INFO);
        when(mottakTjeneste.mottaInntektsmelding(request, PERSON_INFO)).thenReturn(forventetSvar);

        var svar = inntektsmeldingApiRest.sendInntektsmelding(request);

        assertThat(svar.success()).isTrue();
        assertThat(svar.inntektsmeldingUuid()).isEqualTo(inntektsmeldingUuid);
        var rekkefølge = inOrder(tilgang, personTjeneste, mottakTjeneste);
        rekkefølge.verify(tilgang).sjekkErSystembruker();
        rekkefølge.verify(tilgang).harArbeidsforholdIBedriften(PERSON_IDENT, ORGNR_DTO, request.startdato());
        rekkefølge.verify(personTjeneste).hentPersonFraIdent(PERSON_IDENT);
        rekkefølge.verify(mottakTjeneste).mottaInntektsmelding(request, PERSON_INFO);
    }

    @Test
    void skal_avvise_inntektsmelding_fra_ikke_systembruker_før_arbeidsforholdsoppslag() {
        var request = lagSendInntektsmeldingRequest(UUID.randomUUID());
        doThrow(new ManglerTilgangException("IM-00403", "Mangler tilgang")).when(tilgang).sjekkErSystembruker();

        assertThrows(ManglerTilgangException.class, () -> inntektsmeldingApiRest.sendInntektsmelding(request));

        verify(tilgang, never()).harArbeidsforholdIBedriften(any(), any(), any());
        verifyNoInteractions(personTjeneste, mottakTjeneste);
    }

    @Test
    void skal_returnere_mangler_arbeidsforhold_for_inntektsmelding_uten_arbeidsforhold_i_bedriften() {
        var request = lagSendInntektsmeldingRequest(UUID.randomUUID());
        when(tilgang.harArbeidsforholdIBedriften(PERSON_IDENT, ORGNR_DTO, request.startdato())).thenReturn(false);

        var svar = inntektsmeldingApiRest.sendInntektsmelding(request);

        assertThat(svar.success()).isFalse();
        assertThat(svar.inntektsmeldingUuid()).isNull();
        assertThat(svar.feilinformasjon().feilkode()).isEqualTo(FeilkodeDto.MANGLER_ARBEIDSFORHOLD);
        assertThat(svar.feilinformasjon().referanseId()).isEqualTo(request.foresporselUuid().toString());
        verifyNoInteractions(personTjeneste, mottakTjeneste);
    }

    @Test
    void skal_returnere_feil_ved_ingen_aktørId() {
        var forespørselUuid = UUID.randomUUID();
        var request = lagSendInntektsmeldingRequest(forespørselUuid);

        gittArbeidsforholdIBedriften(request.startdato());
        when(personTjeneste.hentPersonFraIdent(PERSON_IDENT)).thenReturn(null);

        var svar = inntektsmeldingApiRest.sendInntektsmelding(request);

        assertThat(svar.success()).isFalse();
        assertThat(svar.feilinformasjon().feilkode()).isEqualTo(FeilkodeDto.INGEN_AKTØR_ID);
    }

    @Test
    void skal_hente_inntektsmeldinger_med_filter() {
        var forespørselUuid = UUID.randomUUID();
        var inntektsmeldingUuid = UUID.randomUUID();
        var filterRequest = new HentInntektsmeldingerRequest(new OrganisasjonsnummerDto(ORGNUMMER), null, null, null, null, null,  null, null);
        var forventetDto = lagInntektsmeldingDto(inntektsmeldingUuid, forespørselUuid);
        when(inntektsmeldingApiTjeneste.hentInntektsmeldinger(filterRequest)).thenReturn(List.of(forventetDto));

        var response = inntektsmeldingApiRest.hentInntektsmeldinger(filterRequest);

        assertThat(response.getStatus()).isEqualTo(HttpStatus.OK_200);
        assertThat(((HentInntektsmeldingerResponse) response.getEntity()).inntektsmeldinger()).asList().containsExactly(forventetDto);
        verify(inntektsmeldingApiTjeneste).hentInntektsmeldinger(filterRequest);
    }

    @Test
    void skal_sende_refusjonskrav_omsorgspenger_ok() {
        var inntektsmeldingUuid = UUID.randomUUID();
        var request = lagRefusjonOmsorgspengerRequest();
        var forventetSvar = new SendRefusjonOmsorgspengerResponse(true, inntektsmeldingUuid, null);

        gittArbeidsforholdIBedriften(request.startdato());
        when(personTjeneste.hentPersonFraIdent(PERSON_IDENT)).thenReturn(PERSON_INFO);
        when(mottakTjeneste.mottaInntektsmeldingForOmsorgspengerRefusjon(request, PERSON_INFO)).thenReturn(forventetSvar);

        var svar = inntektsmeldingApiRest.sendRefusjonskravOmsorgspenger(request);

        assertThat(svar.success()).isTrue();
        assertThat(svar.inntektsmeldingUuid()).isEqualTo(inntektsmeldingUuid);
        var rekkefølge = inOrder(tilgang, personTjeneste, mottakTjeneste);
        rekkefølge.verify(tilgang).sjekkErSystembruker();
        rekkefølge.verify(tilgang).harArbeidsforholdIBedriften(PERSON_IDENT, ORGNR_DTO, request.startdato());
        rekkefølge.verify(personTjeneste).hentPersonFraIdent(PERSON_IDENT);
        rekkefølge.verify(mottakTjeneste).mottaInntektsmeldingForOmsorgspengerRefusjon(request, PERSON_INFO);
    }

    @Test
    void skal_avvise_refusjonskrav_fra_ikke_systembruker_før_arbeidsforholdsoppslag() {
        var request = lagRefusjonOmsorgspengerRequest();
        doThrow(new ManglerTilgangException("IM-00403", "Mangler tilgang")).when(tilgang).sjekkErSystembruker();

        assertThrows(ManglerTilgangException.class, () -> inntektsmeldingApiRest.sendRefusjonskravOmsorgspenger(request));

        verify(tilgang, never()).harArbeidsforholdIBedriften(any(), any(), any());
        verifyNoInteractions(personTjeneste, mottakTjeneste);
    }

    @Test
    void skal_returnere_mangler_arbeidsforhold_for_refusjonskrav_uten_arbeidsforhold_i_bedriften() {
        var request = lagRefusjonOmsorgspengerRequest();
        when(tilgang.harArbeidsforholdIBedriften(PERSON_IDENT, ORGNR_DTO, request.startdato())).thenReturn(false);

        var svar = inntektsmeldingApiRest.sendRefusjonskravOmsorgspenger(request);

        assertThat(svar.success()).isFalse();
        assertThat(svar.inntektsmeldingUuid()).isNull();
        assertThat(svar.feilinformasjon().feilkode()).isEqualTo(FeilkodeDto.MANGLER_ARBEIDSFORHOLD);
        assertThat(svar.feilinformasjon().referanseId()).isEqualTo(null);
        verifyNoInteractions(personTjeneste, mottakTjeneste);
    }

    @Test
    void skal_returnere_feil_ved_ingen_aktørId_for_refusjonskrav() {
        var request = lagRefusjonOmsorgspengerRequest();

        gittArbeidsforholdIBedriften(request.startdato());
        when(personTjeneste.hentPersonFraIdent(PERSON_IDENT)).thenReturn(null);

        var svar = inntektsmeldingApiRest.sendRefusjonskravOmsorgspenger(request);

        assertThat(svar.success()).isFalse();
        assertThat(svar.feilinformasjon().feilkode()).isEqualTo(FeilkodeDto.INGEN_AKTØR_ID);
    }

    private void gittArbeidsforholdIBedriften(LocalDate startdato) {
        when(tilgang.harArbeidsforholdIBedriften(PERSON_IDENT, ORGNR_DTO, startdato)).thenReturn(true);
    }

    private InntektsmeldingDto lagInntektsmeldingDto(UUID inntektsmeldingUuid, UUID forespørselUuid) {
        return new InntektsmeldingDto(
            1L,
            inntektsmeldingUuid,
            forespørselUuid,
            new FødselsnummerDto(FNR),
            YtelseTypeDto.PLEIEPENGER_SYKT_BARN,
            new OrganisasjonsnummerDto(ORGNUMMER),
            new KontaktpersonDto("Kontakt Person", "99999999"),
            LocalDate.now(),
            new BigDecimal("50000"),
            LocalDateTime.now(),
            null,
            null,
            new AvsenderSystemDto("NAV_NO", "1.0"),
            List.of(),
            List.of(),
            List.of(),
            InntektsmeldingStatusDto.GODKJENT,
            null
        );
    }

    private SendInntektsmeldingRequest lagSendInntektsmeldingRequest(UUID forespørselUuid) {
        return new SendInntektsmeldingRequest(
            forespørselUuid,
            new FødselsnummerDto(FNR),
            new OrganisasjonsnummerDto(ORGNUMMER),
            LocalDate.now(),
            YtelseTypeDto.PLEIEPENGER_SYKT_BARN,
            new KontaktpersonDto("Kontakt Person", "99999999"),
            new BigDecimal("50000"),
            List.of(),
            List.of(),
            List.of(),
            null
        );
    }

    private SendRefusjonOmsorgspengerRequest lagRefusjonOmsorgspengerRequest() {
        var omsorgspenger = new OmsorgspengerDto(
            true,
            List.of(new PeriodeDto(LocalDate.now(), LocalDate.now().plusDays(2))),
            List.of(),
            null
        );
        return new SendRefusjonOmsorgspengerRequest(
            new FødselsnummerDto(FNR),
            new OrganisasjonsnummerDto(ORGNUMMER),
            LocalDate.now(),
            new KontaktpersonDto("Kontakt Person", "99999999"),
            new BigDecimal("50000"),
            List.of(),
            new AvsenderSystemDto("NAV_NO", "1.0"),
            omsorgspenger
        );
    }
}
