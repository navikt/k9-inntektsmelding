package no.nav.familie.inntektsmelding.imapi.inntektsmelding;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import no.nav.familie.inntektsmelding.forespørsel.modell.ForespørselEntitet;
import no.nav.familie.inntektsmelding.forespørsel.tjenester.ForespørselBehandlingTjeneste;
import no.nav.familie.inntektsmelding.forespørsel.tjenester.LukkeÅrsak;
import no.nav.familie.inntektsmelding.imdialog.modell.InntektsmeldingEntitet;
import no.nav.familie.inntektsmelding.imdialog.modell.InntektsmeldingRepository;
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
import no.nav.familie.inntektsmelding.koder.InntektsmeldingStatus;
import no.nav.familie.inntektsmelding.koder.Ytelsetype;
import no.nav.familie.inntektsmelding.metrikker.MetrikkerTjeneste;
import no.nav.familie.inntektsmelding.typer.dto.OrganisasjonsnummerDto;
import no.nav.k9.inntektsmelding.felles.FeilInfo;
import no.nav.k9.inntektsmelding.felles.FeilkodeDto;
import no.nav.k9.inntektsmelding.felles.InntektsmeldingStatusDto;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.SendInntektsmeldingRequest;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.SendInntektsmeldingResponse;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.SendRefusjonOmsorgspengerRequest;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.SendRefusjonOmsorgspengerResponse;
import no.nav.vedtak.exception.TekniskException;
import no.nav.vedtak.felles.prosesstask.api.ProsessTaskData;
import no.nav.vedtak.felles.prosesstask.api.ProsessTaskTjeneste;

@ApplicationScoped
public class InntektsmeldingApiMottakTjeneste {
    private static final Logger LOG = LoggerFactory.getLogger(InntektsmeldingApiMottakTjeneste.class);
    private static final BigDecimal AKSEPTERT_AVVIK_FØR_REDUKSJON = new BigDecimal("50");
    private static final BigDecimal AKSEPTERT_AVVIK_ETTER_REDUKSJON = new BigDecimal("10");
    static final LocalDate REDUSERT_AVVIK_FOM = LocalDate.of(2027, 1, 11);

    private ForespørselBehandlingTjeneste forespørselBehandlingTjeneste;
    private InntektsmeldingRepository inntektsmeldingRepository;
    private ProsessTaskTjeneste prosessTaskTjeneste;
    private InntektTjeneste inntektTjeneste;
    private InntektsmeldingTjeneste inntektsmeldingTjeneste;
    private PersonTjeneste personTjeneste;
    private ArbeidsforholdTjeneste arbeidsforholdTjeneste;

    InntektsmeldingApiMottakTjeneste() {
        // CDI
    }

    @Inject
    public InntektsmeldingApiMottakTjeneste(ForespørselBehandlingTjeneste forespørselBehandlingTjeneste,
                                            InntektsmeldingRepository inntektsmeldingRepository,
                                            ProsessTaskTjeneste prosessTaskTjeneste,
                                            InntektTjeneste inntektTjeneste,
                                            InntektsmeldingTjeneste inntektsmeldingTjeneste, PersonTjeneste personTjeneste,
                                            ArbeidsforholdTjeneste arbeidsforholdTjeneste) {
        this.forespørselBehandlingTjeneste = forespørselBehandlingTjeneste;
        this.inntektsmeldingRepository = inntektsmeldingRepository;
        this.prosessTaskTjeneste = prosessTaskTjeneste;
        this.inntektTjeneste = inntektTjeneste;
        this.inntektsmeldingTjeneste = inntektsmeldingTjeneste;
        this.personTjeneste = personTjeneste;
        this.arbeidsforholdTjeneste = arbeidsforholdTjeneste;
    }

    public SendInntektsmeldingResponse mottaInntektsmelding(SendInntektsmeldingRequest request, PersonInfo personInfo) {
        if (!harAktivtArbeidsforhold(request.fødselsnummer().fnr(), request.organisasjonsnummer().orgnr(), request.startdato())) {
            LOG.info("Inntektsmelding avvises. Arbeidstaker har ikke arbeidsforhold i bedriften. forespørselUuid: {}", request.foresporselUuid());
            return new SendInntektsmeldingResponse(false, null, null, manglerArbeidsforhold(request.foresporselUuid().toString()));
        }

        ForespørselEntitet forespørsel = forespørselBehandlingTjeneste.hentForespørsel(request.foresporselUuid()).orElse(null);
        if (forespørsel == null) {
            LOG.info("Finner ikke forespørsel for uuid {}", request.foresporselUuid());
            return new SendInntektsmeldingResponse(false, null, null,
                new FeilInfo(FeilkodeDto.TOM_FORESPOERSEL,
                    "Finner ikke forespørsel for uuid " + request.foresporselUuid(),
                    request.foresporselUuid().toString()));
        }

        if (ForespørselStatus.UTGÅTT.equals(forespørsel.getStatus())) {
            LOG.info("Forespørsel har status utgått, kan ikke motta inntektsmelding. forespørselUuid: {}", request.foresporselUuid());
            return new SendInntektsmeldingResponse(false, null, null,
                new FeilInfo(FeilkodeDto.UGYLDIG_FORESPOERSEL,
                    "Det er ikke tillatt å sende inn en inntektsmelding på en forkastet forespørsel",
                    request.foresporselUuid().toString()));
        }

        InntektsmeldingEntitet nyIm = InntektsmeldingApiMapper.mapTilEntitet(request, personInfo.aktørId(), forespørsel);

        InntektsmeldingEntitet sisteIm = forespørsel.getInntektsmeldinger().stream()
            .max(java.util.Comparator.comparing(InntektsmeldingEntitet::getOpprettetTidspunkt))
            .orElse(null);
        if (sisteIm != null && inntektsmeldingerErLike(nyIm, sisteIm)) {
            LOG.info("Inntektsmelding avvises. Ingen endring sammenlignet med sist innsendt. forespørselUuid: {}", request.foresporselUuid());
            return new SendInntektsmeldingResponse(false, null, null,
                new FeilInfo(FeilkodeDto.DUPLIKAT,
                    "Inntektsmelding avvises. Ingen endring sammenlignet med sist innsendt inntektsmelding med uuid: " + sisteIm.getUuid(),
                    sisteIm.getUuid().toString()));
        }

        settForrigeUtdatertHvisVenterVurdering(forespørsel);

        Optional<FeilInfo> inntektFeil = sjekkInntektMotRapportertInntekt(
            personInfo,
            request.organisasjonsnummer().orgnr(),
            forespørsel.getSkjæringstidspunkt(),
            forespørsel.getYtelseType(),
            nyIm.getMånedInntekt(),
            nyIm.getEndringsårsaker() != null && !nyIm.getEndringsårsaker().isEmpty(),
            request.foresporselUuid());
        if (inntektFeil.isPresent()) {
            if (FeilkodeDto.NEDETID_AINNTEKT.equals(inntektFeil.get().feilkode())) {
                Long imId = lagreImOgOpprettTaskForEtterkontroll(nyIm, forespørsel);
                var lagretEntitet = inntektsmeldingRepository.hentInntektsmelding(imId);
                return new SendInntektsmeldingResponse(true, lagretEntitet.getUuid(), InntektsmeldingStatusDto.MOTTATT, inntektFeil.get());
            }
            return new SendInntektsmeldingResponse(false, null, null, inntektFeil.get());
        }

        Long imId = lagreOgLagJournalførTask(nyIm, forespørsel);
        OrganisasjonsnummerDto orgnummer = new OrganisasjonsnummerDto(request.organisasjonsnummer().orgnr());

        // ved første im skal vi ferdigstille forespørsel. Ved andre skal vi oppdatere arbeidsgiverportalen og dialogporten
        if (sisteIm == null) {
            forespørselBehandlingTjeneste.opprettTaskForFerdigstillForespørsel(
                request.foresporselUuid(), personInfo.aktørId(), orgnummer, LukkeÅrsak.ORDINÆR_INNSENDING, Optional.of(nyIm));
        } else {
            forespørselBehandlingTjeneste.oppdaterPortalerMedEndretInntektsmelding(
                forespørsel, orgnummer, Optional.ofNullable(nyIm.getUuid()));
        }

        InntektsmeldingEntitet lagretEntitet = inntektsmeldingRepository.hentInntektsmelding(imId);
        MetrikkerTjeneste.loggInnsendtInntektsmelding(lagretEntitet);

        return new SendInntektsmeldingResponse(true, lagretEntitet.getUuid(), InntektsmeldingStatusDto.GODKJENT, null);
    }

    public SendRefusjonOmsorgspengerResponse mottaInntektsmeldingForOmsorgspengerRefusjon(SendRefusjonOmsorgspengerRequest request,
                                                                                          PersonInfo personInfo) {
        if (!harAktivtArbeidsforhold(request.fødselsnummer().fnr(), request.organisasjonsnummer().orgnr(), request.startdato())) {
            LOG.info("Refusjonskrav avvises. Arbeidstaker har ikke arbeidsforhold i bedriften.");
            return new SendRefusjonOmsorgspengerResponse(false, null, null, manglerArbeidsforhold(null));
        }

        var orgnummer = new OrganisasjonsnummerDto(request.organisasjonsnummer().orgnr());

        var forespørselUuid = forespørselBehandlingTjeneste.opprettForespørselForOmsorgspengerRefusjonIm(personInfo.aktørId(), orgnummer, request.startdato());

        var forespørsel = forespørselBehandlingTjeneste.hentForespørsel(forespørselUuid)
            .orElseThrow(() -> new IllegalStateException("Finner ikke nyopprettet forespørsel: " + forespørselUuid));

        var nyIm = InntektsmeldingApiMapper.mapTilEntitetOmsorgspengerRefusjon(request, personInfo.aktørId(), forespørsel);

        List<InntektsmeldingEntitet> tidligereInntektsmeldinger = inntektsmeldingRepository.hentInntektsmeldingerFraFilter(
            request.organisasjonsnummer().orgnr(),
            personInfo.aktørId(),
            Ytelsetype.OMSORGSPENGER,
            request.startdato(),
            null,
            null,
            null);

        InntektsmeldingEntitet sisteIm = tidligereInntektsmeldinger.stream()
            .max(java.util.Comparator.comparing(InntektsmeldingEntitet::getOpprettetTidspunkt))
            .orElse(null);

        if (sisteIm != null && inntektsmeldingerErLike(nyIm, sisteIm)) {
            LOG.info("Refusjonskrav avvises. Ingen endring sammenlignet med sist innsendt.");
            return new SendRefusjonOmsorgspengerResponse(false, null, null,
                new FeilInfo(FeilkodeDto.DUPLIKAT,
                    "Refusjonskrav avvises. Ingen endring sammenlignet med sist innsendt inntektsmelding med uuid: " + sisteIm.getUuid(),
                    sisteIm.getUuid().toString()));
        }

        settForrigeUtdatertHvisVenterVurdering(forespørsel);

        Optional<FeilInfo> inntektFeil = sjekkInntektMotRapportertInntekt(
            personInfo,
            request.organisasjonsnummer().orgnr(),
            request.startdato(),
            Ytelsetype.OMSORGSPENGER,
            request.inntekt(),
            request.endringAvInntektÅrsaker() != null && !request.endringAvInntektÅrsaker().isEmpty(),
            forespørselUuid);
        if (inntektFeil.isPresent()) {
            if (FeilkodeDto.NEDETID_AINNTEKT.equals(inntektFeil.get().feilkode())) {
                Long imId = lagreImOgOpprettTaskForEtterkontroll(nyIm, forespørsel);
                var lagretEntitet = inntektsmeldingRepository.hentInntektsmelding(imId);
                return new SendRefusjonOmsorgspengerResponse(true, lagretEntitet.getUuid(), InntektsmeldingStatusDto.MOTTATT, inntektFeil.get());
            }
            return new SendRefusjonOmsorgspengerResponse(false, null, null, inntektFeil.get());
        }

        Long imId = lagreOgLagJournalførTask(nyIm, forespørsel);
        forespørselBehandlingTjeneste.opprettTaskForFerdigstillForespørsel(forespørselUuid, personInfo.aktørId(), orgnummer, LukkeÅrsak.ORDINÆR_INNSENDING, Optional.of(nyIm));

        var lagretEntitet = inntektsmeldingRepository.hentInntektsmelding(imId);
        MetrikkerTjeneste.logginnsendtImOmsorgspengerRefusjon(lagretEntitet);

        return new SendRefusjonOmsorgspengerResponse(true, lagretEntitet.getUuid(), InntektsmeldingStatusDto.GODKJENT, null);
    }

    private boolean harAktivtArbeidsforhold(String fødselsnummer, String orgnr, LocalDate dato) {
        return arbeidsforholdTjeneste.harAktivtArbeidsforhold(new PersonIdent(fødselsnummer), orgnr, dato);
    }

    private static FeilInfo manglerArbeidsforhold(String referanseId) {
        return new FeilInfo(FeilkodeDto.MANGLER_ARBEIDSFORHOLD,
            "Arbeidstaker har ikke et aktivt arbeidsforhold i organisasjonen på startdato",
            referanseId);
    }

    private Optional<FeilInfo> sjekkInntektMotRapportertInntekt(PersonInfo personInfo,
                                                                String orgnr,
                                                                LocalDate skjæringstidspunkt,
                                                                Ytelsetype ytelseType,
                                                                BigDecimal månedInntekt,
                                                                boolean harEndringsårsaker,
                                                                UUID forespørselUuid) {
        Inntektsopplysninger inntektFraAInntekt = inntektTjeneste.hentInntekt(personInfo, skjæringstidspunkt, LocalDate.now(), orgnr, ytelseType);

        if (inntektFraAInntekt.harNedetid()) {
            LOG.warn("Inntektskomponenten har nedetid. ForespørselUuid: {}", forespørselUuid);
            return Optional.of(new FeilInfo(FeilkodeDto.NEDETID_AINNTEKT,
                "Inntektskomponenten har nedetid, og vi kan ikke verifisere inntekt. Prøv igjen om litt.",
                String.valueOf(forespørselUuid)));
        }

        boolean inntektErUlikOgIngenÅrsakOppgitt = avvikerFraAInntekt(inntektFraAInntekt.gjennomsnitt(), månedInntekt, LocalDate.now())
            && !harEndringsårsaker;

        if (inntektErUlikOgIngenÅrsakOppgitt) {
            String feilmelding = String.format(
                "Inntekt i inntektsmelding er ulik inntekt fra A-inntekt, og ingen endringsårsak er oppgitt. Gjennomsnittlig inntekt fra A-inntekt: %s, oppgitt inntekt: %s",
                inntektFraAInntekt.gjennomsnitt(), månedInntekt);
            LOG.info("Ulik inntekt uten endringsårsak. orgnr: {}, startdato: {}, forespørselUuid: {}",
                new OrganisasjonsnummerDto(orgnr), skjæringstidspunkt, forespørselUuid);
            return Optional.of(new FeilInfo(FeilkodeDto.ULIK_INNTEKT, feilmelding, String.valueOf(forespørselUuid)));
        }

        return Optional.empty();
    }

    static BigDecimal akseptertAvvik(LocalDate innsendingsdato) {
        return innsendingsdato.isBefore(REDUSERT_AVVIK_FOM) ? AKSEPTERT_AVVIK_FØR_REDUKSJON : AKSEPTERT_AVVIK_ETTER_REDUKSJON;
    }

    private static boolean avvikerFraAInntekt(BigDecimal gjennomsnittAInntekt, BigDecimal månedInntekt, LocalDate innsendingsdato) {
        return gjennomsnittAInntekt != null
            && gjennomsnittAInntekt.subtract(månedInntekt).abs().compareTo(akseptertAvvik(innsendingsdato)) > 0;
    }

    private boolean inntektsmeldingerErLike(InntektsmeldingEntitet ny, InntektsmeldingEntitet gammel) {
        return Objects.equals(ny.getStartDato(), gammel.getStartDato())
            && Objects.equals(ny.getMånedInntekt(), gammel.getMånedInntekt())
            && Objects.equals(ny.getMånedRefusjon(), gammel.getMånedRefusjon())
            && Objects.equals(ny.getOpphørsdatoRefusjon(), gammel.getOpphørsdatoRefusjon())
            && new HashSet<>(ny.getBorfalteNaturalYtelser()).equals(new HashSet<>(gammel.getBorfalteNaturalYtelser()))
            && new HashSet<>(ny.getRefusjonsendringer()).equals(new HashSet<>(gammel.getRefusjonsendringer()))
            && new HashSet<>(ny.getEndringsårsaker()).equals(new HashSet<>(gammel.getEndringsårsaker()))
            && Objects.equals(ny.getOmsorgspenger(), gammel.getOmsorgspenger());
    }

    public void kontrollerInntektsmeldingEtterNedetid(Long inntektsmeldingId) {
        var inntektsmelding = inntektsmeldingRepository.hentInntektsmelding(inntektsmeldingId);
        if (InntektsmeldingStatus.UTDATERT.equals(inntektsmelding.getStatus())) {
            LOG.info("Inntektsmelding {} er utdatert, hopper over etterkontroll etter nedetid", inntektsmelding.getUuid());
            return;
        }

        PersonInfo personInfo = personTjeneste.hentPersonInfoFraAktørId(inntektsmelding.getAktørId());
        ForespørselEntitet forespørsel = inntektsmelding.getForespørsel();

        Inntektsopplysninger inntektFraAInntekt = inntektTjeneste.hentInntekt(
            personInfo,
            forespørsel.getSkjæringstidspunkt(),
            LocalDate.now(),
            inntektsmelding.getArbeidsgiverIdent(),
            forespørsel.getYtelseType());

        if (inntektFraAInntekt.harNedetid()) {
            // Kaster feil som fører til at vi vil opprette en ny prosesstask som retryer
            throw new TekniskException("K9INNTEKTSMELDING_NEDETID_1", "Nedetid i a-inntekt, får ikke ferdigstilt inntektsmelding " + inntektsmeldingId);
        }

        boolean inntektErUgyldig = avvikerFraAInntekt(inntektFraAInntekt.gjennomsnitt(), inntektsmelding.getMånedInntekt(),
            inntektsmelding.getOpprettetTidspunkt().toLocalDate())
            && (inntektsmelding.getEndringsårsaker() == null || inntektsmelding.getEndringsårsaker().isEmpty());

        if (inntektErUgyldig) {
            inntektsmeldingTjeneste.oppdaterInntektsmeldingStatus(inntektsmelding.getUuid(), InntektsmeldingStatus.AVVIST);
            var feilmelding = String.format(
                "Inntekt i inntektsmelding er ulik inntekt fra A-inntekt, og ingen endringsårsak er oppgitt. Gjennomsnittlig inntekt fra A-inntekt: %s, oppgitt inntekt: %s",
                inntektFraAInntekt.gjennomsnitt(), inntektsmelding.getMånedInntekt());
            forespørselBehandlingTjeneste.sendMeldingOmAvvistInntektsmelding(forespørsel, feilmelding);
        } else {
            opprettTaskForSendTilJoark(inntektsmelding, forespørsel, inntektsmeldingId);
            OrganisasjonsnummerDto orgnummer = new OrganisasjonsnummerDto(inntektsmelding.getArbeidsgiverIdent());
            if (ForespørselStatus.FERDIG.equals(forespørsel.getStatus())) {
                forespørselBehandlingTjeneste.oppdaterPortalerMedEndretInntektsmelding(
                    forespørsel, orgnummer, Optional.ofNullable(inntektsmelding.getUuid()));
            } else {
                forespørselBehandlingTjeneste.opprettTaskForFerdigstillForespørsel(
                    forespørsel.getUuid(), inntektsmelding.getAktørId(), orgnummer, LukkeÅrsak.ORDINÆR_INNSENDING, Optional.of(inntektsmelding));
            }
            MetrikkerTjeneste.loggInnsendtInntektsmelding(inntektsmelding);
        }
    }

    private void settForrigeUtdatertHvisVenterVurdering(ForespørselEntitet forespørsel) {
        forespørsel.getInntektsmeldinger().stream()
            .max(java.util.Comparator.comparing(InntektsmeldingEntitet::getOpprettetTidspunkt))
            .filter(im -> InntektsmeldingStatus.VENTER_VURDERING.equals(im.getStatus()))
            .ifPresent(im -> {
                LOG.info("Forrige inntektsmelding {} venter på vurdering. Setter status utdatert.", im.getUuid());
                inntektsmeldingTjeneste.oppdaterInntektsmeldingStatus(im.getUuid(), InntektsmeldingStatus.UTDATERT);
            });
    }

    private Long lagreImOgOpprettTaskForEtterkontroll(InntektsmeldingEntitet inntektsmelding, ForespørselEntitet forespørsel) {
        LOG.info("Oppretter task for etterkontroll for inntektsmelding {}", inntektsmelding.getUuid());
        Long imId = inntektsmeldingRepository.lagreInntektsmelding(inntektsmelding);
        ProsessTaskData task = ProsessTaskData.forProsessTask(KontrollerInntektsmeldingEtterNedetidTask.class);
        forespørsel.getSaksnummer().ifPresent(task::setSaksnummer);
        task.setProperty(KontrollerInntektsmeldingEtterNedetidTask.KEY_INNTEKTSMELDING_ID, imId.toString());
        prosessTaskTjeneste.lagre(task);
        return imId;
    }

    private Long lagreOgLagJournalførTask(InntektsmeldingEntitet inntektsmelding, ForespørselEntitet forespørsel) {
        LOG.info("Lagrer inntektsmelding fra LPS-system for ytelse {} og saksnummer {}", inntektsmelding.getYtelsetype(), forespørsel.getSaksnummer().orElse(null));
        Long imId = inntektsmeldingRepository.lagreInntektsmelding(inntektsmelding);
        opprettTaskForSendTilJoark(inntektsmelding, forespørsel, imId);
        return imId;
    }

    private void opprettTaskForSendTilJoark(InntektsmeldingEntitet inntektsmelding, ForespørselEntitet forespørsel, Long imId) {
        ProsessTaskData task = ProsessTaskData.forProsessTask(SendTilJoarkTask.class);
        forespørsel.getSaksnummer().ifPresent(task::setSaksnummer);
        task.setProperty(SendTilJoarkTask.KEY_INNTEKTSMELDING_ID, imId.toString());
        task.setProperty(SendTilJoarkTask.KEY_YTELSE_TYPE, inntektsmelding.getYtelsetype().toString());
        prosessTaskTjeneste.lagre(task);
    }
}
