package no.nav.familie.inntektsmelding.imapi.inntektsmelding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import no.nav.familie.inntektsmelding.forespørsel.modell.ForespørselEntitet;
import no.nav.familie.inntektsmelding.forespørsel.tjenester.ForespørselBehandlingTjeneste;
import no.nav.familie.inntektsmelding.imdialog.modell.EndringsårsakEntitet;
import no.nav.familie.inntektsmelding.imdialog.modell.InntektsmeldingEntitet;
import no.nav.familie.inntektsmelding.imdialog.modell.InntektsmeldingRepository;
import no.nav.familie.inntektsmelding.imdialog.modell.KontaktpersonEntitet;
import no.nav.familie.inntektsmelding.imdialog.task.SendTilJoarkTask;
import no.nav.familie.inntektsmelding.imdialog.tjenester.InntektsmeldingTjeneste;
import no.nav.familie.inntektsmelding.integrasjoner.aareg.ArbeidsforholdTjeneste;
import no.nav.familie.inntektsmelding.integrasjoner.inntektskomponent.InntektTjeneste;
import no.nav.familie.inntektsmelding.integrasjoner.inntektskomponent.Inntektsopplysninger;
import no.nav.familie.inntektsmelding.integrasjoner.person.PersonTjeneste;
import no.nav.familie.inntektsmelding.koder.Endringsårsak;
import no.nav.familie.inntektsmelding.koder.ForespørselStatus;
import no.nav.familie.inntektsmelding.koder.ForespørselType;
import no.nav.familie.inntektsmelding.koder.InntektsmeldingStatus;
import no.nav.familie.inntektsmelding.koder.InntektsmeldingType;
import no.nav.familie.inntektsmelding.koder.Kildesystem;
import no.nav.familie.inntektsmelding.koder.Ytelsetype;
import no.nav.familie.inntektsmelding.typer.dto.MånedslønnStatus;
import no.nav.familie.inntektsmelding.typer.entitet.AktørIdEntitet;
import no.nav.vedtak.exception.TekniskException;
import no.nav.vedtak.felles.prosesstask.api.ProsessTaskData;
import no.nav.vedtak.felles.prosesstask.api.ProsessTaskTjeneste;

@ExtendWith(MockitoExtension.class)
class InntektsmeldingApiMottakTjenesteEtterkontrollTest {

    private static final String ORGNR = "999999999";
    private static final LocalDate STARTDATO = LocalDate.of(2024, 1, 1);
    private static final BigDecimal INNTEKT = new BigDecimal("50000");
    private static final AktørIdEntitet AKTØR_ID = new AktørIdEntitet("1234567890123");
    private static final Long ETTERKONTROLL_IM_ID = 99L;

    @Mock
    private ForespørselBehandlingTjeneste forespørselBehandlingTjeneste;
    @Mock
    private InntektsmeldingRepository inntektsmeldingRepository;
    @Mock
    private ProsessTaskTjeneste prosessTaskTjeneste;
    @Mock
    private InntektTjeneste inntektTjeneste;
    private InntektsmeldingTjeneste inntektsmeldingTjeneste;
    @Mock
    private PersonTjeneste personTjeneste;
    @Mock
    private ArbeidsforholdTjeneste arbeidsforholdTjeneste;

    private InntektsmeldingApiMottakTjeneste tjeneste;
    private ForespørselEntitet forespørsel;
    private InntektsmeldingEntitet imEntitet;

    @BeforeEach
    void setUp() {
        inntektsmeldingTjeneste = spy(new InntektsmeldingTjeneste(forespørselBehandlingTjeneste, inntektsmeldingRepository, null, prosessTaskTjeneste));
        tjeneste = new InntektsmeldingApiMottakTjeneste(
            forespørselBehandlingTjeneste, inntektsmeldingRepository, prosessTaskTjeneste, inntektTjeneste, inntektsmeldingTjeneste, personTjeneste,
            arbeidsforholdTjeneste);
        forespørsel = ForespørselEntitet.builder()
            .medOrganisasjonsnummer(ORGNR)
            .medSkjæringstidspunkt(STARTDATO)
            .medAktørId(AKTØR_ID)
            .medYtelseType(Ytelsetype.PLEIEPENGER_SYKT_BARN)
            .medForespørselType(ForespørselType.BESTILT_AV_FAGSYSTEM)
            .build();
        imEntitet = lagImEntitet(List.of());
        when(inntektsmeldingRepository.hentInntektsmelding(ETTERKONTROLL_IM_ID)).thenReturn(imEntitet);
    }

    @Test
    void utdatert_im_hoppes_over() {
        imEntitet.oppdaterStatus(InntektsmeldingStatus.UTDATERT);

        tjeneste.kontrollerInntektsmeldingEtterNedetid(ETTERKONTROLL_IM_ID);

        verifyNoInteractions(inntektTjeneste, prosessTaskTjeneste, forespørselBehandlingTjeneste, inntektsmeldingTjeneste);
    }

    @Test
    void nedetid_kaster_exception_og_status_forblir_venter_vurdering() {
        when(inntektTjeneste.hentInntekt(any(), any(), any(), any(), any()))
            .thenReturn(lagInntektsopplysningerMedNedetid());

        assertThrows(TekniskException.class,
            () -> tjeneste.kontrollerInntektsmeldingEtterNedetid(ETTERKONTROLL_IM_ID));

        // Ingen eksplisitt statusoppdatering skjer ved nedetid - status er allerede VENTER_VURDERING fra opprettelse
        verifyNoInteractions(inntektsmeldingTjeneste, prosessTaskTjeneste, forespørselBehandlingTjeneste);
        assertThat(imEntitet.getStatus()).isEqualTo(InntektsmeldingStatus.VENTER_VURDERING);
    }

    @Test
    void ugyldig_inntekt_uten_årsak_setter_avvist_og_varsler() {
        // diff = |60100 - 50000| = 10100 > akseptert avvik, ingen endringsårsaker
        when(inntektTjeneste.hentInntekt(any(), any(), any(), any(), any()))
            .thenReturn(new Inntektsopplysninger(new BigDecimal("60100"), ORGNR, List.of()));

        tjeneste.kontrollerInntektsmeldingEtterNedetid(ETTERKONTROLL_IM_ID);

        verify(inntektsmeldingTjeneste).oppdaterInntektsmeldingStatus(imEntitet.getUuid(), InntektsmeldingStatus.AVVIST);
        verify(forespørselBehandlingTjeneste).sendMeldingOmAvvistInntektsmelding(eq(forespørsel), any());
        verifyNoInteractions(prosessTaskTjeneste);
    }

    @Test
    void ugyldig_inntekt_med_årsak_godkjennes_og_oppretter_joark_task() {
        // diff = 10100 > akseptert avvik, men endringsårsak er oppgitt → skal ikke avvises
        var årsak = EndringsårsakEntitet.builder().medÅrsak(Endringsårsak.BONUS).build();
        var imMedÅrsak = lagImEntitet(List.of(årsak));
        when(inntektsmeldingRepository.hentInntektsmelding(ETTERKONTROLL_IM_ID)).thenReturn(imMedÅrsak);
        when(inntektTjeneste.hentInntekt(any(), any(), any(), any(), any()))
            .thenReturn(new Inntektsopplysninger(new BigDecimal("60100"), ORGNR, List.of()));

        tjeneste.kontrollerInntektsmeldingEtterNedetid(ETTERKONTROLL_IM_ID);

        assertThat(imMedÅrsak.getStatus()).isEqualTo(InntektsmeldingStatus.GODKJENT);
        var taskCaptor = ArgumentCaptor.forClass(ProsessTaskData.class);
        verify(prosessTaskTjeneste).lagre(taskCaptor.capture());
        assertThat(taskCaptor.getValue().taskType().value()).isEqualTo(SendTilJoarkTask.TASK_TYPE);
        verify(forespørselBehandlingTjeneste, never()).sendMeldingOmAvvistInntektsmelding(any(), any());
    }

    @Test
    void gyldig_inntekt_oppretter_joark_task_og_ferdigstiller_åpen_forespørsel() {
        when(inntektTjeneste.hentInntekt(any(), any(), any(), any(), any()))
            .thenReturn(new Inntektsopplysninger(INNTEKT, ORGNR, List.of()));

        tjeneste.kontrollerInntektsmeldingEtterNedetid(ETTERKONTROLL_IM_ID);

        assertThat(imEntitet.getStatus()).isEqualTo(InntektsmeldingStatus.GODKJENT);
        var taskCaptor = ArgumentCaptor.forClass(ProsessTaskData.class);
        verify(prosessTaskTjeneste).lagre(taskCaptor.capture());
        assertThat(taskCaptor.getValue().taskType().value()).isEqualTo(SendTilJoarkTask.TASK_TYPE);
        verify(forespørselBehandlingTjeneste).opprettTaskForFerdigstillForespørsel(any(), any(), any(), any(), any());
        verify(forespørselBehandlingTjeneste, never()).oppdaterPortalerMedEndretInntektsmelding(any(), any(), any());
    }

    @Test
    void gyldig_inntekt_oppretter_joark_task_og_oppdaterer_portaler_ved_ferdig_forespørsel() {
        forespørsel.setStatus(ForespørselStatus.FERDIG);
        when(inntektTjeneste.hentInntekt(any(), any(), any(), any(), any()))
            .thenReturn(new Inntektsopplysninger(INNTEKT, ORGNR, List.of()));

        tjeneste.kontrollerInntektsmeldingEtterNedetid(ETTERKONTROLL_IM_ID);

        assertThat(imEntitet.getStatus()).isEqualTo(InntektsmeldingStatus.GODKJENT);
        var taskCaptor = ArgumentCaptor.forClass(ProsessTaskData.class);
        verify(prosessTaskTjeneste).lagre(taskCaptor.capture());
        assertThat(taskCaptor.getValue().taskType().value()).isEqualTo(SendTilJoarkTask.TASK_TYPE);
        verify(forespørselBehandlingTjeneste).oppdaterPortalerMedEndretInntektsmelding(eq(forespørsel), any(), any());
        verify(forespørselBehandlingTjeneste, never()).opprettTaskForFerdigstillForespørsel(any(), any(), any(), any(), any());
    }

    @Test
    void avvik_på_30_godtas_når_im_ble_sendt_inn_før_redusert_avviksgrense() {
        imEntitet = lagImEntitet(List.of(), InntektsmeldingApiMottakTjeneste.REDUSERT_AVVIK_FOM.minusDays(1).atTime(12, 0));
        when(inntektsmeldingRepository.hentInntektsmelding(ETTERKONTROLL_IM_ID)).thenReturn(imEntitet);
        when(inntektTjeneste.hentInntekt(any(), any(), any(), any(), any()))
            .thenReturn(new Inntektsopplysninger(new BigDecimal("50030"), ORGNR, List.of()));

        tjeneste.kontrollerInntektsmeldingEtterNedetid(ETTERKONTROLL_IM_ID);

        assertThat(imEntitet.getStatus()).isEqualTo(InntektsmeldingStatus.GODKJENT);
        verify(prosessTaskTjeneste).lagre(any(ProsessTaskData.class));
    }

    @Test
    void avvik_på_30_avvises_når_im_ble_sendt_inn_etter_redusert_avviksgrense() {
        imEntitet = lagImEntitet(List.of(), InntektsmeldingApiMottakTjeneste.REDUSERT_AVVIK_FOM.atStartOfDay());
        when(inntektsmeldingRepository.hentInntektsmelding(ETTERKONTROLL_IM_ID)).thenReturn(imEntitet);
        when(inntektTjeneste.hentInntekt(any(), any(), any(), any(), any()))
            .thenReturn(new Inntektsopplysninger(new BigDecimal("50030"), ORGNR, List.of()));

        tjeneste.kontrollerInntektsmeldingEtterNedetid(ETTERKONTROLL_IM_ID);

        verify(inntektsmeldingTjeneste).oppdaterInntektsmeldingStatus(imEntitet.getUuid(), InntektsmeldingStatus.AVVIST);
        verifyNoInteractions(prosessTaskTjeneste);
    }

    // ---- Hjelpemetoder ----

    private InntektsmeldingEntitet lagImEntitet(List<EndringsårsakEntitet> endringsårsaker) {
        return lagImEntitet(endringsårsaker, LocalDateTime.now());
    }

    private InntektsmeldingEntitet lagImEntitet(List<EndringsårsakEntitet> endringsårsaker, LocalDateTime opprettetTidspunkt) {
        return InntektsmeldingEntitet.builder()
            .medOpprettetTidspunkt(opprettetTidspunkt)
            .medAktørId(AKTØR_ID)
            .medArbeidsgiverIdent(ORGNR)
            .medMånedInntekt(INNTEKT)
            .medKildesystem(Kildesystem.LØNN_OG_PERSONAL_SYSTEM)
            .medInntektsmeldingType(InntektsmeldingType.ORDINÆR)
            .medStartDato(STARTDATO)
            .medYtelsetype(Ytelsetype.PLEIEPENGER_SYKT_BARN)
            .medKontaktperson(new KontaktpersonEntitet("Ola Nordmann", "12345678"))
            .medEndringsårsaker(endringsårsaker)
            .medBortfaltNaturalytelser(List.of())
            .medRefusjonsendringer(List.of())
            .medForespørsel(forespørsel)
            .build();
    }

    private Inntektsopplysninger lagInntektsopplysningerMedNedetid() {
        return new Inntektsopplysninger(null, ORGNR,
            List.of(new Inntektsopplysninger.InntektMåned(null, YearMonth.now().minusMonths(1), MånedslønnStatus.NEDETID_AINNTEKT)));
    }
}

