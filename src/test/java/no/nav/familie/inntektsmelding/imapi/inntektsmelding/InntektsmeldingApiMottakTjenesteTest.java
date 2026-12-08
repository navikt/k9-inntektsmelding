package no.nav.familie.inntektsmelding.imapi.inntektsmelding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import no.nav.familie.inntektsmelding.forespørsel.modell.ForespørselEntitet;
import no.nav.familie.inntektsmelding.forespørsel.tjenester.ForespørselBehandlingTjeneste;
import no.nav.familie.inntektsmelding.imdialog.modell.DelvisFraværsPeriodeEntitet;
import no.nav.familie.inntektsmelding.imdialog.modell.FraværsPeriodeEntitet;
import no.nav.familie.inntektsmelding.imdialog.modell.InntektsmeldingEntitet;
import no.nav.familie.inntektsmelding.imdialog.modell.InntektsmeldingRepository;
import no.nav.familie.inntektsmelding.imdialog.modell.KontaktpersonEntitet;
import no.nav.familie.inntektsmelding.imdialog.modell.LpsSystemInfoEntitet;
import no.nav.familie.inntektsmelding.imdialog.modell.OmsorgspengerEntitet;
import no.nav.familie.inntektsmelding.imdialog.modell.PeriodeEntitet;
import no.nav.familie.inntektsmelding.imdialog.task.KontrollerInntektsmeldingEtterNedetidTask;
import no.nav.familie.inntektsmelding.imdialog.task.SendTilJoarkTask;
import no.nav.familie.inntektsmelding.imdialog.tjenester.InntektsmeldingTjeneste;
import no.nav.familie.inntektsmelding.integrasjoner.aareg.ArbeidsforholdTjeneste;
import no.nav.familie.inntektsmelding.integrasjoner.inntektskomponent.InntektTjeneste;
import no.nav.familie.inntektsmelding.integrasjoner.inntektskomponent.Inntektsopplysninger;
import no.nav.familie.inntektsmelding.integrasjoner.person.PersonIdent;
import no.nav.familie.inntektsmelding.integrasjoner.person.PersonInfo;
import no.nav.familie.inntektsmelding.integrasjoner.person.PersonTjeneste;
import no.nav.familie.inntektsmelding.koder.ForespørselStatus;
import no.nav.familie.inntektsmelding.koder.ForespørselType;
import no.nav.familie.inntektsmelding.koder.InntektsmeldingType;
import no.nav.familie.inntektsmelding.koder.Kildesystem;
import no.nav.familie.inntektsmelding.koder.Ytelsetype;
import no.nav.familie.inntektsmelding.typer.dto.MånedslønnStatus;
import no.nav.familie.inntektsmelding.typer.entitet.AktørIdEntitet;
import no.nav.k9.inntektsmelding.felles.AvsenderSystemDto;
import no.nav.k9.inntektsmelding.felles.EndringsårsakDto;
import no.nav.k9.inntektsmelding.felles.EndringsårsakerDto;
import no.nav.k9.inntektsmelding.felles.FeilkodeDto;
import no.nav.k9.inntektsmelding.felles.FødselsnummerDto;
import no.nav.k9.inntektsmelding.felles.KontaktpersonDto;
import no.nav.k9.inntektsmelding.felles.OmsorgspengerDto;
import no.nav.k9.inntektsmelding.felles.OrganisasjonsnummerDto;
import no.nav.k9.inntektsmelding.felles.PeriodeDto;
import no.nav.k9.inntektsmelding.felles.YtelseTypeDto;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.SendInntektsmeldingRequest;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.SendRefusjonOmsorgspengerRequest;
import no.nav.vedtak.felles.prosesstask.api.ProsessTaskData;
import no.nav.vedtak.felles.prosesstask.api.ProsessTaskTjeneste;

@ExtendWith(MockitoExtension.class)
class InntektsmeldingApiMottakTjenesteTest {

    private static final String ORGNR = "999999999";
    private static final String FNR = "12345678901";
    private static final UUID FORESPORSEL_UUID = UUID.randomUUID();
    private static final LocalDate STARTDATO = LocalDate.of(2024, 1, 1);
    private static final BigDecimal INNTEKT = new BigDecimal("50000");
    private static final AktørIdEntitet AKTØR_ID = new AktørIdEntitet("1234567890123");
    private static final PersonInfo PERSON_INFO = new PersonInfo("Ola", "Kari","Nordmann", new PersonIdent("12345678901"), new AktørIdEntitet(AKTØR_ID.getAktørId()), LocalDate.of(1990, 1, 1), "99887766");

    @Mock
    private ForespørselBehandlingTjeneste forespørselBehandlingTjeneste;
    @Mock
    private InntektsmeldingRepository inntektsmeldingRepository;
    @Mock
    private ProsessTaskTjeneste prosessTaskTjeneste;
    @Mock
    private InntektTjeneste inntektTjeneste;
    @Mock
    private InntektsmeldingTjeneste inntektsmeldingTjeneste;
    @Mock
    private PersonTjeneste personTjeneste;
    @Mock
    private ArbeidsforholdTjeneste arbeidsforholdTjeneste;

    private InntektsmeldingApiMottakTjeneste tjeneste;

    @BeforeEach
    void setUp() {
        tjeneste = new InntektsmeldingApiMottakTjeneste(
            forespørselBehandlingTjeneste, inntektsmeldingRepository, prosessTaskTjeneste, inntektTjeneste, inntektsmeldingTjeneste, personTjeneste,
            arbeidsforholdTjeneste);
        lenient().when(arbeidsforholdTjeneste.harAktivtArbeidsforhold(new PersonIdent(FNR), ORGNR, STARTDATO)).thenReturn(true);
    }

    @Test
    void inntektsmelding_uten_aktivt_arbeidsforhold_i_bedriften_avvises() {
        when(arbeidsforholdTjeneste.harAktivtArbeidsforhold(new PersonIdent(FNR), ORGNR, STARTDATO)).thenReturn(false);

        var response = tjeneste.mottaInntektsmelding(lagRequest(), PERSON_INFO);

        assertThat(response.success()).isFalse();
        assertThat(response.inntektsmeldingUuid()).isNull();
        assertThat(response.feilinformasjon().feilkode()).isEqualTo(FeilkodeDto.MANGLER_ARBEIDSFORHOLD);
        assertThat(response.feilinformasjon().referanseId()).isEqualTo(FORESPORSEL_UUID.toString());
        verifyNoInteractions(forespørselBehandlingTjeneste, inntektTjeneste, inntektsmeldingRepository, prosessTaskTjeneste);
    }

    @Test
    void refusjonskrav_uten_aktivt_arbeidsforhold_i_bedriften_avvises() {
        when(arbeidsforholdTjeneste.harAktivtArbeidsforhold(new PersonIdent(FNR), ORGNR, STARTDATO)).thenReturn(false);

        var response = tjeneste.mottaInntektsmeldingForOmsorgspengerRefusjon(lagRefusjonOmsorgspengerRequest(), PERSON_INFO);

        assertThat(response.success()).isFalse();
        assertThat(response.inntektsmeldingUuid()).isNull();
        assertThat(response.feilinformasjon().feilkode()).isEqualTo(FeilkodeDto.MANGLER_ARBEIDSFORHOLD);
        assertThat(response.feilinformasjon().referanseId()).isNull();
        verifyNoInteractions(forespørselBehandlingTjeneste, inntektTjeneste, inntektsmeldingRepository, prosessTaskTjeneste);
    }

    @Test
    void forespørsel_ikke_funnet_returnerer_feil() {
        when(forespørselBehandlingTjeneste.hentForespørsel(FORESPORSEL_UUID)).thenReturn(Optional.empty());

        var response = tjeneste.mottaInntektsmelding(lagRequest(), PERSON_INFO);

        assertThat(response.success()).isFalse();
        assertThat(response.feilinformasjon().feilkode()).isEqualTo(FeilkodeDto.TOM_FORESPOERSEL);
        verifyNoInteractions(inntektTjeneste, inntektsmeldingRepository, prosessTaskTjeneste);
    }

    @Test
    void forespørsel_med_status_utgått_returnerer_feil() {
        var forespørsel = lagForespørsel();
        forespørsel.setStatus(ForespørselStatus.UTGÅTT);
        when(forespørselBehandlingTjeneste.hentForespørsel(FORESPORSEL_UUID)).thenReturn(Optional.of(forespørsel));

        var response = tjeneste.mottaInntektsmelding(lagRequest(), PERSON_INFO);

        assertThat(response.success()).isFalse();
        assertThat(response.feilinformasjon().feilkode()).isEqualTo(FeilkodeDto.UGYLDIG_FORESPOERSEL);
        verifyNoInteractions(inntektTjeneste, inntektsmeldingRepository, prosessTaskTjeneste);
    }

    @ParameterizedTest
    @EnumSource(value = ForespørselType.class, names = {"ARBEIDSGIVERINITIERT_NYANSATT", "ARBEIDSGIVERINITIERT_UREGISTRERT"})
    void arbeidsgiverinitiert_forespørsel_returnerer_feil(ForespørselType forespørselType) {
        var forespørsel = ForespørselEntitet.builder()
            .medOrganisasjonsnummer(ORGNR)
            .medSkjæringstidspunkt(STARTDATO)
            .medAktørId(AKTØR_ID)
            .medYtelseType(Ytelsetype.PLEIEPENGER_SYKT_BARN)
            .medForespørselType(forespørselType)
            .build();
        when(forespørselBehandlingTjeneste.hentForespørsel(FORESPORSEL_UUID)).thenReturn(Optional.of(forespørsel));

        var response = tjeneste.mottaInntektsmelding(lagRequest(), PERSON_INFO);

        assertThat(response.success()).isFalse();
        assertThat(response.feilinformasjon().feilkode()).isEqualTo(FeilkodeDto.UGYLDIG_FORESPOERSEL);
        verifyNoInteractions(inntektTjeneste, inntektsmeldingRepository, prosessTaskTjeneste);
    }

    @Test
    void duplikat_inntektsmelding_avvises() {
        var forespørsel = spy(lagForespørsel());
        var eksisterendeIm = lagMatchendeInntektsmeldingEntitet(forespørsel);
        when(forespørsel.getInntektsmeldinger()).thenReturn(List.of(eksisterendeIm));
        when(forespørselBehandlingTjeneste.hentForespørsel(FORESPORSEL_UUID)).thenReturn(Optional.of(forespørsel));

        var response = tjeneste.mottaInntektsmelding(lagRequest(), PERSON_INFO);

        assertThat(response.success()).isFalse();
        assertThat(response.feilinformasjon().feilkode()).isEqualTo(FeilkodeDto.DUPLIKAT);
        verifyNoInteractions(inntektTjeneste, inntektsmeldingRepository, prosessTaskTjeneste);
    }

    @Test
    void nedetid_ainntekt_lagrer_med_venter_vurdering() {
        var forespørsel = lagForespørsel();
        when(forespørselBehandlingTjeneste.hentForespørsel(FORESPORSEL_UUID)).thenReturn(Optional.of(forespørsel));
        when(inntektTjeneste.hentInntekt(any(), any(), any(), any(), any()))
            .thenReturn(lagInntektsopplysningerMedNedetid());
        var lagretEntitet = stubLagring(forespørsel);

        var response = tjeneste.mottaInntektsmelding(lagRequest(), PERSON_INFO);

        assertThat(response.success()).isTrue();
        assertThat(response.inntektsmeldingUuid()).isEqualTo(lagretEntitet.getUuid());
        assertThat(response.feilinformasjon().feilkode()).isEqualTo(FeilkodeDto.NEDETID_AINNTEKT);
        verify(inntektsmeldingRepository).lagreInntektsmelding(any());
        var taskCaptor = ArgumentCaptor.forClass(ProsessTaskData.class);
        verify(prosessTaskTjeneste).lagre(taskCaptor.capture());
        assertThat(taskCaptor.getValue().taskType().value()).isEqualTo(KontrollerInntektsmeldingEtterNedetidTask.TASK_TYPE);
    }

    @Test
    void ulik_inntekt_uten_endringsårsak_returnerer_feil() {
        var forespørsel = lagForespørsel();
        when(forespørselBehandlingTjeneste.hentForespørsel(FORESPORSEL_UUID)).thenReturn(Optional.of(forespørsel));
        // Gjennomsnitt 60100 − oppgitt 50000 = diff 10100 > 50 (AKSEPTERT_AVVIK), ingen endringsårsak
        when(inntektTjeneste.hentInntekt(any(), any(), any(), any(), any()))
            .thenReturn(new Inntektsopplysninger(new BigDecimal("60100"), ORGNR, List.of()));

        var response = tjeneste.mottaInntektsmelding(lagRequest(), PERSON_INFO);

        assertThat(response.success()).isFalse();
        assertThat(response.feilinformasjon().feilkode()).isEqualTo(FeilkodeDto.ULIK_INNTEKT);
        verifyNoInteractions(inntektsmeldingRepository, prosessTaskTjeneste);
    }

    @Test
    void ulik_inntekt_med_endringsårsak_godtas() {
        var forespørsel = lagForespørsel();
        when(forespørselBehandlingTjeneste.hentForespørsel(FORESPORSEL_UUID)).thenReturn(Optional.of(forespørsel));
        when(inntektTjeneste.hentInntekt(any(), any(), any(), any(), any()))
            .thenReturn(new Inntektsopplysninger(new BigDecimal("60100"), ORGNR, List.of()));
        stubLagring(forespørsel);

        var response = tjeneste.mottaInntektsmelding(lagRequestMedEndringsårsak(), PERSON_INFO);

        assertThat(response.success()).isTrue();
    }

    @Test
    void inntekt_innenfor_akseptert_avvik_godtas() {
        var forespørsel = lagForespørsel();
        when(forespørselBehandlingTjeneste.hentForespørsel(FORESPORSEL_UUID)).thenReturn(Optional.of(forespørsel));
        // diff = 50030 − 50000 = 30 ≤ 50 (AKSEPTERT_AVVIK)
        when(inntektTjeneste.hentInntekt(any(), any(), any(), any(), any()))
            .thenReturn(new Inntektsopplysninger(new BigDecimal("50030"), ORGNR, List.of()));
        stubLagring(forespørsel);

        var response = tjeneste.mottaInntektsmelding(lagRequest(), PERSON_INFO);

        assertThat(response.success()).isTrue();
    }

    @Test
    void ok_flyt_lagrer_og_ferdigstiller() {
        var forespørsel = lagForespørsel();
        when(forespørselBehandlingTjeneste.hentForespørsel(FORESPORSEL_UUID)).thenReturn(Optional.of(forespørsel));
        when(inntektTjeneste.hentInntekt(any(), any(), any(), any(), any()))
            .thenReturn(new Inntektsopplysninger(INNTEKT, ORGNR, List.of()));
        var lagretEntitet = stubLagring(forespørsel);

        var response = tjeneste.mottaInntektsmelding(lagRequest(), PERSON_INFO);

        assertThat(response.success()).isTrue();
        assertThat(response.inntektsmeldingUuid()).isEqualTo(lagretEntitet.getUuid());
        verify(inntektsmeldingRepository).lagreInntektsmelding(any());
        var taskCaptor = ArgumentCaptor.forClass(ProsessTaskData.class);
        verify(prosessTaskTjeneste).lagre(taskCaptor.capture());
        assertThat(taskCaptor.getValue().taskType().value()).isEqualTo(SendTilJoarkTask.TASK_TYPE);
        verify(forespørselBehandlingTjeneste).opprettTaskForFerdigstillForespørsel(eq(FORESPORSEL_UUID), any(), any(), any(), any());
    }

    @Test
    void ok_flyt_med_omsorgspenger_bruker_ferdigstill_med_fraværsperioder() {
        var forespørsel = lagForespørselForOmsorgspenger(ForespørselType.BESTILT_AV_FAGSYSTEM);
        when(forespørselBehandlingTjeneste.hentForespørsel(FORESPORSEL_UUID)).thenReturn(Optional.of(forespørsel));
        when(inntektTjeneste.hentInntekt(any(), any(), any(), any(), any()))
            .thenReturn(new Inntektsopplysninger(INNTEKT, ORGNR, List.of()));
        var lagretEntitet = stubLagringMedOmsorgspenger(forespørsel);

        var response = tjeneste.mottaInntektsmelding(lagRequestMedOmsorgspenger(), PERSON_INFO);

        assertThat(response.success()).isTrue();
        assertThat(response.inntektsmeldingUuid()).isEqualTo(lagretEntitet.getUuid());
        verify(inntektsmeldingRepository).lagreInntektsmelding(any());
        var taskCaptor = ArgumentCaptor.forClass(ProsessTaskData.class);
        verify(prosessTaskTjeneste).lagre(taskCaptor.capture());
        assertThat(taskCaptor.getValue().taskType().value()).isEqualTo(SendTilJoarkTask.TASK_TYPE);
        verify(forespørselBehandlingTjeneste).opprettTaskForFerdigstillForespørsel(eq(FORESPORSEL_UUID), any(), any(), any(), any());
    }

    @Test
    void omsorgspenger_refusjon_lagrer_og_ferdigstiller() {
        var forespørselUuid = UUID.randomUUID();
        var forespørsel = lagForespørselForOmsorgspenger(ForespørselType.OMSORGSPENGER_REFUSJON);
        when(forespørselBehandlingTjeneste.opprettForespørselForOmsorgspengerRefusjonIm(eq(AKTØR_ID), any(), any()))
            .thenReturn(forespørselUuid);
        when(forespørselBehandlingTjeneste.hentForespørsel(forespørselUuid)).thenReturn(Optional.of(forespørsel));
        when(inntektsmeldingRepository.hentInntektsmeldingerFraFilter(eq(ORGNR), eq(AKTØR_ID), eq(Ytelsetype.OMSORGSPENGER), eq(STARTDATO), isNull(), isNull()))
            .thenReturn(List.of());
        when(inntektTjeneste.hentInntekt(any(), any(), any(), any(), any()))
            .thenReturn(new Inntektsopplysninger(INNTEKT, ORGNR, List.of()));
        var lagretEntitet = stubLagringMedOmsorgspenger(forespørsel);

        var response = tjeneste.mottaInntektsmeldingForOmsorgspengerRefusjon(lagRefusjonOmsorgspengerRequest(), PERSON_INFO);

        assertThat(response.success()).isTrue();
        assertThat(response.inntektsmeldingUuid()).isEqualTo(lagretEntitet.getUuid());
        verify(inntektsmeldingRepository).lagreInntektsmelding(any());
        var taskCaptor = ArgumentCaptor.forClass(ProsessTaskData.class);
        verify(prosessTaskTjeneste).lagre(taskCaptor.capture());
        assertThat(taskCaptor.getValue().taskType().value()).isEqualTo(SendTilJoarkTask.TASK_TYPE);
        verify(forespørselBehandlingTjeneste).opprettTaskForFerdigstillForespørsel(eq(forespørselUuid), any(), any(), any(), any());
    }

    @Test
    void nedetid_ainntekt_lagrer_omsorgspenger_refusjon_med_venter_vurdering() {
        var forespørselUuid = UUID.randomUUID();
        var forespørsel = lagForespørselForOmsorgspenger(ForespørselType.OMSORGSPENGER_REFUSJON);
        when(forespørselBehandlingTjeneste.opprettForespørselForOmsorgspengerRefusjonIm(eq(AKTØR_ID), any(), any()))
            .thenReturn(forespørselUuid);
        when(forespørselBehandlingTjeneste.hentForespørsel(forespørselUuid)).thenReturn(Optional.of(forespørsel));
        when(inntektsmeldingRepository.hentInntektsmeldingerFraFilter(eq(ORGNR), eq(AKTØR_ID), eq(Ytelsetype.OMSORGSPENGER), eq(STARTDATO), isNull(), isNull()))
            .thenReturn(List.of());
        when(inntektTjeneste.hentInntekt(any(), any(), any(), any(), any()))
            .thenReturn(lagInntektsopplysningerMedNedetid());
        stubLagringMedOmsorgspenger(forespørsel);

        var response = tjeneste.mottaInntektsmeldingForOmsorgspengerRefusjon(lagRefusjonOmsorgspengerRequest(), PERSON_INFO);

        assertThat(response.success()).isTrue();
        assertThat(response.feilinformasjon().feilkode()).isEqualTo(FeilkodeDto.NEDETID_AINNTEKT);
        verify(inntektsmeldingRepository).lagreInntektsmelding(any());
        var taskCaptor = ArgumentCaptor.forClass(ProsessTaskData.class);
        verify(prosessTaskTjeneste).lagre(taskCaptor.capture());
        assertThat(taskCaptor.getValue().taskType().value()).isEqualTo(KontrollerInntektsmeldingEtterNedetidTask.TASK_TYPE);
    }

    @Test
    void ulik_inntekt_uten_årsak_stopper_omsorgspenger_refusjon() {
        var forespørselUuid = UUID.randomUUID();
        var forespørsel = lagForespørselForOmsorgspenger(ForespørselType.OMSORGSPENGER_REFUSJON);
        when(forespørselBehandlingTjeneste.opprettForespørselForOmsorgspengerRefusjonIm(eq(AKTØR_ID), any(), any()))
            .thenReturn(forespørselUuid);
        when(forespørselBehandlingTjeneste.hentForespørsel(forespørselUuid)).thenReturn(Optional.of(forespørsel));
        when(inntektsmeldingRepository.hentInntektsmeldingerFraFilter(eq(ORGNR), eq(AKTØR_ID), eq(Ytelsetype.OMSORGSPENGER), eq(STARTDATO), isNull(), isNull()))
            .thenReturn(List.of());
        when(inntektTjeneste.hentInntekt(any(), any(), any(), any(), any()))
            .thenReturn(new Inntektsopplysninger(new BigDecimal("60100"), ORGNR, List.of()));

        var response = tjeneste.mottaInntektsmeldingForOmsorgspengerRefusjon(lagRefusjonOmsorgspengerRequest(), PERSON_INFO);

        assertThat(response.success()).isFalse();
        assertThat(response.feilinformasjon().feilkode()).isEqualTo(FeilkodeDto.ULIK_INNTEKT);
        verify(inntektsmeldingRepository, never()).lagreInntektsmelding(any());
        verifyNoInteractions(prosessTaskTjeneste);
    }

    @Test
    void duplikat_omsorgspenger_refusjonskrav_avvises() {
        var forespørselUuid = UUID.randomUUID();
        var forespørsel = lagForespørselForOmsorgspenger(ForespørselType.OMSORGSPENGER_REFUSJON);
        var request = lagRefusjonOmsorgspengerRequest();
        var eksisterendeIm = lagMatchendeInntektsmeldingEntitet(request);

        when(inntektsmeldingRepository.hentInntektsmeldingerFraFilter(eq(ORGNR), eq(AKTØR_ID), eq(Ytelsetype.OMSORGSPENGER), eq(STARTDATO), isNull(), isNull()))
            .thenReturn(List.of(eksisterendeIm));
        when(forespørselBehandlingTjeneste.opprettForespørselForOmsorgspengerRefusjonIm(eq(AKTØR_ID), any(), any()))
            .thenReturn(forespørselUuid);
        when(forespørselBehandlingTjeneste.hentForespørsel(forespørselUuid)).thenReturn(Optional.of(forespørsel));
        var response = tjeneste.mottaInntektsmeldingForOmsorgspengerRefusjon(request, PERSON_INFO);

        assertThat(response.success()).isFalse();
        assertThat(response.feilinformasjon().feilkode()).isEqualTo(FeilkodeDto.DUPLIKAT);
    }

    // ---- Hjelpemetoder ----

    private SendInntektsmeldingRequest lagRequest() {
        return new SendInntektsmeldingRequest(
            FORESPORSEL_UUID,
            new FødselsnummerDto(FNR),
            new OrganisasjonsnummerDto(ORGNR),
            STARTDATO,
            YtelseTypeDto.PLEIEPENGER_SYKT_BARN,
            new KontaktpersonDto("Ola Nordmann", "12345678"),
            INNTEKT,
            List.of(),
            List.of(),
            List.of(),
            new AvsenderSystemDto("TestSystem", "1.0")
        );
    }

    private SendInntektsmeldingRequest lagRequestMedEndringsårsak() {
        return new SendInntektsmeldingRequest(
            FORESPORSEL_UUID,
            new FødselsnummerDto(FNR),
            new OrganisasjonsnummerDto(ORGNR),
            STARTDATO,
            YtelseTypeDto.PLEIEPENGER_SYKT_BARN,
            new KontaktpersonDto("Ola Nordmann", "12345678"),
            INNTEKT,
            List.of(),
            List.of(),
            List.of(new EndringsårsakerDto(EndringsårsakDto.TARIFFENDRING, null, null, null)),
            new AvsenderSystemDto("TestSystem", "1.0")
        );
    }

    private SendInntektsmeldingRequest lagRequestMedOmsorgspenger() {
        return new SendInntektsmeldingRequest(
            FORESPORSEL_UUID,
            new FødselsnummerDto(FNR),
            new OrganisasjonsnummerDto(ORGNR),
            STARTDATO,
            YtelseTypeDto.OMSORGSPENGER,
            new KontaktpersonDto("Ola Nordmann", "12345678"),
            INNTEKT,
            List.of(),
            List.of(),
            List.of(),
            new AvsenderSystemDto("TestSystem", "1.0")
        );
    }

    private SendRefusjonOmsorgspengerRequest lagRefusjonOmsorgspengerRequest() {
        var omsorgspenger = new OmsorgspengerDto(
            true,
            List.of(new PeriodeDto(STARTDATO, STARTDATO.plusDays(2))),
            List.of(),
            null
        );
        return new SendRefusjonOmsorgspengerRequest(
            new FødselsnummerDto(FNR),
            new OrganisasjonsnummerDto(ORGNR),
            STARTDATO,
            new KontaktpersonDto("Ola Nordmann", "12345678"),
            INNTEKT,
            List.of(),
            new AvsenderSystemDto("TestSystem", "1.0"),
            omsorgspenger
        );
    }

    private ForespørselEntitet lagForespørsel() {
        return ForespørselEntitet.builder()
            .medOrganisasjonsnummer(ORGNR)
            .medSkjæringstidspunkt(STARTDATO)
            .medAktørId(AKTØR_ID)
            .medYtelseType(Ytelsetype.PLEIEPENGER_SYKT_BARN)
            .medForespørselType(ForespørselType.BESTILT_AV_FAGSYSTEM)
            .build();
    }

    private ForespørselEntitet lagForespørselForOmsorgspenger(ForespørselType forespørselType) {
        return ForespørselEntitet.builder()
            .medOrganisasjonsnummer(ORGNR)
            .medSkjæringstidspunkt(STARTDATO)
            .medAktørId(AKTØR_ID)
            .medYtelseType(Ytelsetype.OMSORGSPENGER)
            .medForespørselType(forespørselType)
            .build();
    }

    /**
     * Bygger en InntektsmeldingEntitet med de samme feltverdiene som
     * InntektsmeldingApiMapper ville produsert fra lagRequest(), slik at
     * duplikat-sjekken i inntektsmeldingerErLike() slår til.
     */
    private InntektsmeldingEntitet lagMatchendeInntektsmeldingEntitet(ForespørselEntitet forespørsel) {
        return InntektsmeldingEntitet.builder()
            .medAktørId(AKTØR_ID)
            .medArbeidsgiverIdent(ORGNR)
            .medMånedInntekt(INNTEKT)
            .medKildesystem(Kildesystem.LØNN_OG_PERSONAL_SYSTEM)
            .medInntektsmeldingType(InntektsmeldingType.ORDINÆR)
            .medStartDato(STARTDATO)
            .medYtelsetype(Ytelsetype.PLEIEPENGER_SYKT_BARN)
            .medKontaktperson(new KontaktpersonEntitet("Ola Nordmann", "12345678"))
            .medEndringsårsaker(List.of())
            .medBortfaltNaturalytelser(List.of())
            .medRefusjonsendringer(List.of())
            .medLpsSystemInfo(LpsSystemInfoEntitet.builder()
                .medNavn("TestSystem")
                .medVersjon("1.0")
                .build())
            .medForespørsel(forespørsel)
            .build();
    }

    private InntektsmeldingEntitet lagMatchendeInntektsmeldingEntitet(SendRefusjonOmsorgspengerRequest request) {
        return InntektsmeldingEntitet.builder()
            .medAktørId(AKTØR_ID)
            .medArbeidsgiverIdent(ORGNR)
            .medMånedInntekt(INNTEKT)
            .medMånedRefusjon(INNTEKT)
            .medKildesystem(Kildesystem.LØNN_OG_PERSONAL_SYSTEM)
            .medInntektsmeldingType(InntektsmeldingType.OMSORGSPENGER_REFUSJON)
            .medStartDato(STARTDATO)
            .medYtelsetype(Ytelsetype.OMSORGSPENGER)
            .medKontaktperson(new KontaktpersonEntitet("Ola Nordmann", "12345678"))
            .medEndringsårsaker(List.of())
            .medBortfaltNaturalytelser(List.of())
            .medRefusjonsendringer(List.of())
            .medLpsSystemInfo(LpsSystemInfoEntitet.builder()
                .medNavn("TestSystem")
                .medVersjon("1.0")
                .build())
            .medOmsorgspenger(OmsorgspengerEntitet.builder()
                .medDelvisFraværsPerioder(request.omsorgspenger().fraværDelerAvDagen().stream().map(periode -> new DelvisFraværsPeriodeEntitet(periode.dato(), periode.timer())).toList())
                .medFraværsPerioder(request.omsorgspenger().fraværHeleDager().stream().map(periode -> new FraværsPeriodeEntitet(PeriodeEntitet.fraOgMedTilOgMed(periode.fom(), periode.tom()))).toList())
                .medHarUtbetaltPliktigeDager(request.omsorgspenger().harUtbetaltPliktigeDager())
                .build())
            .build();
    }

    private Inntektsopplysninger lagInntektsopplysningerMedNedetid() {
        return new Inntektsopplysninger(null, ORGNR,
            List.of(new Inntektsopplysninger.InntektMåned(null, YearMonth.now().minusMonths(1), MånedslønnStatus.NEDETID_AINNTEKT)));
    }

    private InntektsmeldingEntitet stubLagring(ForespørselEntitet forespørsel) {
        var lagretEntitet = lagMatchendeInntektsmeldingEntitet(forespørsel);
        when(inntektsmeldingRepository.lagreInntektsmelding(any())).thenReturn(1L);
        when(inntektsmeldingRepository.hentInntektsmelding(1L)).thenReturn(lagretEntitet);
        return lagretEntitet;
    }

    private InntektsmeldingEntitet stubLagringMedOmsorgspenger(ForespørselEntitet forespørsel) {
        var omsorgspenger = OmsorgspengerEntitet.builder()
            .medHarUtbetaltPliktigeDager(true)
            .medFraværsPerioder(List.of())
            .medDelvisFraværsPerioder(List.of())
            .build();
        var entitet = InntektsmeldingEntitet.builder()
            .medAktørId(AKTØR_ID)
            .medArbeidsgiverIdent(ORGNR)
            .medMånedInntekt(INNTEKT)
            .medKildesystem(Kildesystem.LØNN_OG_PERSONAL_SYSTEM)
            .medInntektsmeldingType(InntektsmeldingType.OMSORGSPENGER_REFUSJON)
            .medStartDato(STARTDATO)
            .medYtelsetype(Ytelsetype.OMSORGSPENGER)
            .medKontaktperson(new KontaktpersonEntitet("Ola Nordmann", "12345678"))
            .medEndringsårsaker(List.of())
            .medBortfaltNaturalytelser(List.of())
            .medRefusjonsendringer(List.of())
            .medLpsSystemInfo(LpsSystemInfoEntitet.builder().medNavn("TestSystem").medVersjon("1.0").build())
            .medOmsorgspenger(omsorgspenger)
            .medForespørsel(forespørsel)
            .build();
        when(inntektsmeldingRepository.lagreInntektsmelding(any())).thenReturn(2L);
        when(inntektsmeldingRepository.hentInntektsmelding(2L)).thenReturn(entitet);
        return entitet;
    }
}

