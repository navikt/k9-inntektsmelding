package no.nav.familie.inntektsmelding.imapi.inntektsmelding;

import static no.nav.familie.inntektsmelding.imapi.inntektsmelding.InntektsmeldingApiMapper.mapYtelsetype;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import no.nav.familie.inntektsmelding.forespørsel.modell.ForespørselEntitet;
import no.nav.familie.inntektsmelding.forespørsel.tjenester.ForespørselBehandlingTjeneste;
import no.nav.familie.inntektsmelding.imdialog.modell.InntektsmeldingEntitet;
import no.nav.familie.inntektsmelding.imdialog.modell.InntektsmeldingRepository;
import no.nav.familie.inntektsmelding.integrasjoner.person.PersonIdent;
import no.nav.familie.inntektsmelding.integrasjoner.person.PersonTjeneste;
import no.nav.familie.inntektsmelding.koder.InntektsmeldingStatus;
import no.nav.familie.inntektsmelding.koder.Ytelsetype;
import no.nav.familie.inntektsmelding.typer.entitet.AktørIdEntitet;
import no.nav.familie.inntektsmelding.utils.LoepenrSynlighet;
import no.nav.k9.inntektsmelding.felles.InntektsmeldingStatusDto;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.HentInntektsmeldingerRequest;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.InntektsmeldingDto;

@ApplicationScoped
public class InntektsmeldingApiTjeneste {
    private static final Logger LOG = LoggerFactory.getLogger(InntektsmeldingApiTjeneste.class);

    private InntektsmeldingRepository inntektsmeldingRepository;
    private ForespørselBehandlingTjeneste forespørselBehandlingTjeneste;
    private PersonTjeneste personTjeneste;

    InntektsmeldingApiTjeneste() {
        // CDI
    }

    @Inject
    public InntektsmeldingApiTjeneste(InntektsmeldingRepository inntektsmeldingRepository,
                                      ForespørselBehandlingTjeneste forespørselBehandlingTjeneste,
                                      PersonTjeneste personTjeneste) {
        this.inntektsmeldingRepository = inntektsmeldingRepository;
        this.forespørselBehandlingTjeneste = forespørselBehandlingTjeneste;
        this.personTjeneste = personTjeneste;
    }

    public Optional<InntektsmeldingDto> hentInntektsmelding(UUID inntektsmeldingUuid) {
        return inntektsmeldingRepository.hentInntektsmeldingForUuid(inntektsmeldingUuid)
            .map(entitet -> {
                var personIdent = personTjeneste.finnPersonIdentForAktørId(entitet.getAktørId());
                return InntektsmeldingApiMapper.mapFraEntitet(entitet, personIdent);
            });
    }

    public List<InntektsmeldingDto> hentInntektsmeldinger(HentInntektsmeldingerRequest request) {
        if (request.forespørselUuid() != null) {
            return hentInntektsmeldingerForForespørsel(request);
        }
        return hentInntektsmeldingerFraFilter(request);
    }

    private List<InntektsmeldingDto> hentInntektsmeldingerForForespørsel(HentInntektsmeldingerRequest request) {
        // Må beregnes før dataene leses, ellers kan grensen være nyere enn det databasen viste da radene ble lest
        var synlighetsgrense = LoepenrSynlighet.synlighetsgrense();

        AktørIdEntitet aktørId = null;
        if (request.fnr() != null) {
            aktørId = personTjeneste.finnAktørIdForPersonIdent(request.fnr().fnr()).orElse(null);
            if (aktørId == null) {
                LOG.warn("Finner ikke aktørId ved henting av inntektsmelding for forespørsel, returnerer tom liste");
                return List.of();
            }
        }

        Ytelsetype ytelsetype = request.ytelseType() != null ? mapYtelsetype(request.ytelseType()) : null;
        final AktørIdEntitet aktørIdFinal = aktørId;

        var brukDatofilter = request.loepenr() == null;
        var statuser = tilStatuser(request.status());

        var kandidater = forespørselBehandlingTjeneste.hentForespørsel(request.forespørselUuid())
            .map(ForespørselEntitet::getInntektsmeldinger)
            .orElse(List.of())
            .stream()
            .filter(im -> im.getArbeidsgiverIdent().equals(request.orgnr().orgnr()))
            .filter(im -> aktørIdFinal == null || im.getAktørId().equals(aktørIdFinal))
            .filter(im -> ytelsetype == null || im.getYtelsetype() == ytelsetype)
            .filter(im -> request.loepenr() == null || im.getLoepenr() > request.loepenr())
            .toList();

        // Øvre grense: første løpenummer som er for ferskt. Rader etter den holdes tilbake, slik at cursoren ikke kan passere den.
        var førsteFerskeLoepenr = request.loepenr() == null ? Long.MAX_VALUE : kandidater.stream()
            .filter(im -> !im.getOpprettetTidspunkt().isBefore(synlighetsgrense))
            .mapToLong(InntektsmeldingEntitet::getLoepenr)
            .min()
            .orElse(Long.MAX_VALUE);

        return kandidater.stream()
            .filter(im -> im.getLoepenr() < førsteFerskeLoepenr)
            .filter(im -> !brukDatofilter || request.fom() == null || !im.getStartDato().isBefore(request.fom()))
            .filter(im -> !brukDatofilter || request.tom() == null || !im.getStartDato().isAfter(request.tom()))
            .filter(im -> statuser == null || statuser.contains(im.getStatus()))
            .map(inntektsmelding -> {
                var personIdent = personTjeneste.finnPersonIdentForAktørId(inntektsmelding.getAktørId());
                return InntektsmeldingApiMapper.mapFraEntitet(inntektsmelding, personIdent);
            })
            .toList();
    }

    private List<InntektsmeldingDto> hentInntektsmeldingerFraFilter(HentInntektsmeldingerRequest request) {
        AktørIdEntitet aktørId = null;
        if (request.fnr() != null) {
            aktørId = personTjeneste.finnAktørIdForPersonIdent(request.fnr().fnr()).orElse(null);
            if (aktørId == null) {
                LOG.warn("Finner ikke aktørId ved henting av inntektsmelding fra filter, returnerer tom liste");
                return List.of();
            }
        }

        Ytelsetype ytelsetype = request.ytelseType() != null ? mapYtelsetype(request.ytelseType()) : null;
        List<InntektsmeldingEntitet> inntektsmeldinger = inntektsmeldingRepository.hentInntektsmeldingerFraFilter(
            request.orgnr().orgnr(), aktørId, ytelsetype, request.fom(), request.tom(), request.loepenr(), tilStatuser(request.status()));

        Set<AktørIdEntitet> aktørIder = inntektsmeldinger.stream().map(im -> im.getAktørId()).collect(Collectors.toSet());
        Map<AktørIdEntitet, PersonIdent> aktørIdPersonIdentMap = personTjeneste.finnPersonIdentForAktørIdBolk(aktørIder);

        return inntektsmeldinger.stream()
            .map(im -> {
                var personIdent = aktørIdPersonIdentMap.get(im.getAktørId());
                if (personIdent == null) {
                    throw new IllegalArgumentException("Finner ikke fødselsnummer for aktørId.");
                }
                return InntektsmeldingApiMapper.mapFraEntitet(im, personIdent);
            })
            .toList();
    }

    private static Set<InntektsmeldingStatus> tilStatuser(InntektsmeldingStatusDto requestedStatus) {
        if (requestedStatus == null) {
            return null;
        }
        return switch (requestedStatus) {
            case GODKJENT -> Set.of(InntektsmeldingStatus.GODKJENT);
            case MOTTATT -> Set.of(InntektsmeldingStatus.VENTER_VURDERING, InntektsmeldingStatus.UTDATERT);
            case AVVIST -> Set.of(InntektsmeldingStatus.AVVIST);
        };
    }
}
