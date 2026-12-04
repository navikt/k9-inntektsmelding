package no.nav.familie.inntektsmelding.forespørsel.tjenester;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import no.nav.familie.inntektsmelding.forespørsel.modell.ForespørselEntitet;
import no.nav.familie.inntektsmelding.forespørsel.modell.ForespørselRepository;
import no.nav.familie.inntektsmelding.koder.ForespørselStatus;
import no.nav.familie.inntektsmelding.koder.ForespørselType;
import no.nav.familie.inntektsmelding.koder.Ytelsetype;
import no.nav.familie.inntektsmelding.typer.dto.OrganisasjonsnummerDto;
import no.nav.familie.inntektsmelding.typer.dto.PeriodeDto;
import no.nav.familie.inntektsmelding.typer.dto.SaksnummerDto;
import no.nav.familie.inntektsmelding.typer.entitet.AktørIdEntitet;

@ApplicationScoped
public class ForespørselTjeneste {

    private ForespørselRepository forespørselRepository;

    @Inject
    public ForespørselTjeneste(ForespørselRepository forespørselRepository) {
        this.forespørselRepository = forespørselRepository;
    }

    public ForespørselTjeneste() {
    }

    public UUID opprettForespørsel(LocalDate skjæringstidspunkt,
                                   Ytelsetype ytelseType,
                                   AktørIdEntitet brukerAktørId,
                                   OrganisasjonsnummerDto orgnr,
                                   SaksnummerDto saksnummer,
                                   LocalDate førsteUttaksdato,
                                   List<PeriodeDto> etterspurtePerioder,
                                   ForespørselType forespørselType) {
        return forespørselRepository.lagreForespørsel(skjæringstidspunkt, ytelseType, brukerAktørId.getAktørId(), orgnr.orgnr(),
            saksnummer.saksnr(), forespørselType, førsteUttaksdato, etterspurtePerioder);
    }

    public UUID opprettForespørselUtenFagsaksnummer(LocalDate skjæringstidspunkt,
                                                    AktørIdEntitet brukerAktørId,
                                                    OrganisasjonsnummerDto orgnr,
                                                    Ytelsetype ytelsetype,
                                                    ForespørselType forespørselType) {
        return forespørselRepository.lagreForespørsel(skjæringstidspunkt, ytelsetype, brukerAktørId.getAktørId(), orgnr.orgnr(),
            null, forespørselType, skjæringstidspunkt, null);
    }

    public void setOppgaveId(UUID forespørselUUID, String oppgaveId) {
        forespørselRepository.oppdaterOppgaveId(forespørselUUID, oppgaveId);
    }

    public void setDialogportenUuid(UUID forespørselUuid, UUID dialogportenUuid) {
        forespørselRepository.oppdaterDialogportenUuid(forespørselUuid, dialogportenUuid);

    }

    public void setArbeidsgiverNotifikasjonSakId(UUID forespørselUUID, String arbeidsgiverNotifikasjonSakId) {
        forespørselRepository.oppdaterArbeidsgiverNotifikasjonSakId(forespørselUUID, arbeidsgiverNotifikasjonSakId);

    }

    public void ferdigstillForespørsel(String arbeidsgiverNotifikasjonSakId) {
        forespørselRepository.ferdigstillForespørsel(arbeidsgiverNotifikasjonSakId);
    }

    public void settForespørselTilUtgått(String arbeidsgiverNotifikasjonSakId) {
        forespørselRepository.settForespørselTilUtgått(arbeidsgiverNotifikasjonSakId);
    }

    public List<ForespørselEntitet> finnÅpneForespørslerForFagsak(SaksnummerDto saksnummer) {
        return forespørselRepository.finnÅpenForespørsel(saksnummer);
    }

    public Optional<ForespørselEntitet> hentForespørsel(UUID forespørselUuid) {
        return forespørselRepository.hentForespørsel(forespørselUuid);
    }

    public List<ForespørselEntitet> finnForespørslerForAktørid(AktørIdEntitet aktørId, Ytelsetype ytelsetype) {
        return forespørselRepository.finnForespørslerForAktørId(aktørId, ytelsetype);
    }

    public List<ForespørselEntitet> finnForespørslerForFagsak(SaksnummerDto saksnummer) {
        return forespørselRepository.hentForespørsler(saksnummer);
    }

    public List<ForespørselEntitet> finnAlleForespørsler(AktørIdEntitet aktørId, Ytelsetype ytelsetype, String orgnr) {
        return forespørselRepository.finnAlleForespørsler(aktørId, ytelsetype, orgnr);
    }

    public void oppdaterForespørselMedNyeEtterspurtePerioder(UUID forespørselUuid, List<PeriodeDto> etterspurtePerioder) {
        forespørselRepository.oppdaterForespørselMedNyeEtterspurtePerioder(forespørselUuid, etterspurtePerioder);
    }

    public List<ForespørselEntitet> hentForespørslerFraFilter(String orgnr,
                                                              AktørIdEntitet aktørId,
                                                              ForespørselStatus status,
                                                              Ytelsetype ytelseType,
                                                              LocalDate fom,
                                                              LocalDate tom,
                                                              Long fraLoepenr,
                                                              Set<ForespørselType> ekskluderteTyper) {
        return forespørselRepository.hentForespørslerFraFilter(orgnr, aktørId, status, ytelseType, fom, tom, fraLoepenr, ekskluderteTyper);
    }
}
