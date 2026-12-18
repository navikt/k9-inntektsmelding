package no.nav.familie.inntektsmelding.imdialog.modell;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import no.nav.familie.inntektsmelding.koder.ForespørselType;
import no.nav.familie.inntektsmelding.koder.InntektsmeldingStatus;
import no.nav.familie.inntektsmelding.koder.InntektsmeldingType;
import no.nav.familie.inntektsmelding.koder.Ytelsetype;
import no.nav.familie.inntektsmelding.typer.dto.OrganisasjonsnummerDto;
import no.nav.familie.inntektsmelding.typer.entitet.AktørIdEntitet;
import no.nav.familie.inntektsmelding.utils.LoepenrSynlighet;

@Dependent
public class InntektsmeldingRepository {

    private EntityManager entityManager;
    private static final Logger LOG = LoggerFactory.getLogger(InntektsmeldingRepository.class);

    public InntektsmeldingRepository() {
        // CDI
    }

    @Inject
    public InntektsmeldingRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public Long lagreInntektsmelding(InntektsmeldingEntitet inntektsmeldingEntitet) {
        entityManager.persist(inntektsmeldingEntitet);
        entityManager.flush();
        return inntektsmeldingEntitet.getId();
    }

    public InntektsmeldingEntitet hentInntektsmelding(long inntektsmeldingId) {
        return entityManager.find(InntektsmeldingEntitet.class, inntektsmeldingId);
    }

    public Optional<InntektsmeldingEntitet> hentInntektsmeldingForUuid(UUID uuid) {
        var query = entityManager.createQuery(
                "FROM InntektsmeldingEntitet where uuid = :uuid",
                InntektsmeldingEntitet.class)
            .setParameter("uuid", uuid);
        return query.getResultStream().findFirst();
    }

    public List<InntektsmeldingEntitet> hentGodkjenteInntektsmeldingerMellomLoepenr(long loepenrFra, long loepenrTil, int maksAntall) {
        return entityManager.createQuery(
                "FROM InntektsmeldingEntitet where loepenr > :fra and loepenr < :til and status = :status order by loepenr asc",
                InntektsmeldingEntitet.class)
            .setParameter("fra", loepenrFra)
            .setParameter("til", loepenrTil)
            .setParameter("status", InntektsmeldingStatus.GODKJENT)
            .setMaxResults(maksAntall)
            .getResultList();
    }

    public void oppdaterStatus(UUID inntektsmeldingUuid, InntektsmeldingStatus status) {
        var entitet = hentInntektsmeldingForUuid(inntektsmeldingUuid)
            .orElseThrow(() -> new IllegalStateException("Finner ikke inntektsmelding for uuid " + inntektsmeldingUuid));
        entitet.oppdaterStatus(status);
        entityManager.flush();
    }

    public List<InntektsmeldingEntitet> hentInntektsmeldingerFraFilter(String orgnr,
                                                                       AktørIdEntitet aktørId,
                                                                       Ytelsetype ytelsetype,
                                                                       LocalDate fom,
                                                                       LocalDate tom,
                                                                       Long fraLoepenr,
                                                                       Set<InntektsmeldingStatus> statuser) {
        // fom/tom ignoreres når løpenummer brukes som cursor, ellers kan rader hoppes over permanent
        var brukDatofilter = fraLoepenr == null;
        var jpql = new StringBuilder("FROM InntektsmeldingEntitet im where im.arbeidsgiverIdent = :orgnr");
        if (aktørId != null) {
            jpql.append(" and im.aktørId = :aktørId");
        }
        if (ytelsetype != null) {
            jpql.append(" and im.ytelsetype = :ytelsetype");
        }
        if (brukDatofilter && fom != null) {
            jpql.append(" and im.startDato >= :fom");
        }
        if (brukDatofilter && tom != null) {
            jpql.append(" and im.startDato <= :tom");
        }
        // Filtreres før begrensningen på antall rader, ellers kan en cursor bli stående fast bak rader med annen status
        if (statuser != null) {
            jpql.append(" and im.status in :statuser");
        }
        if (fraLoepenr != null) {
            // Øvre grense: første løpenummer som er for ferskt. Rader etter den holdes tilbake, slik at cursoren ikke kan passere den.
            jpql.append(" and im.loepenr > :fraLoepenr")
                .append(" and im.loepenr < coalesce((select min(f.loepenr) from InntektsmeldingEntitet f")
                .append(" where f.arbeidsgiverIdent = :orgnr");
            if (aktørId != null) {
                jpql.append(" and f.aktørId = :aktørId");
            }
            if (ytelsetype != null) {
                jpql.append(" and f.ytelsetype = :ytelsetype");
            }
            jpql.append(" and f.loepenr > :fraLoepenr and f.opprettetTidspunkt >= :synlighetsgrense), :ingenGrense)")
                .append(" order by im.loepenr asc");
        } else {
            jpql.append(" order by im.opprettetTidspunkt desc");
        }

        var query = entityManager.createQuery(jpql.toString(), InntektsmeldingEntitet.class)
            .setParameter("orgnr", orgnr);
        if (aktørId != null) {
            query.setParameter("aktørId", aktørId);
        }
        if (ytelsetype != null) {
            query.setParameter("ytelsetype", ytelsetype);
        }
        if (brukDatofilter && fom != null) {
            query.setParameter("fom", fom);
        }
        if (brukDatofilter && tom != null) {
            query.setParameter("tom", tom);
        }
        if (statuser != null) {
            query.setParameter("statuser", statuser);
        }
        if (fraLoepenr != null) {
            query.setParameter("fraLoepenr", fraLoepenr);
            query.setParameter("synlighetsgrense", LoepenrSynlighet.synlighetsgrense());
            query.setParameter("ingenGrense", Long.MAX_VALUE);
        }

        query.setMaxResults(1001);
        var result = query.getResultList();
        if (result.size() == 1001) {
            LOG.warn("Hentet 1000 inntektsmeldinger for orgnr {}, men det finnes flere som ikke er hentet ut", OrganisasjonsnummerDto.masker(orgnr));
            var redusertListe = new ArrayList<>(result);
            redusertListe.removeLast();
            return redusertListe;
        }
        return result;
    }

    public List<InntektsmeldingEntitet> hentInntektsmeldingerForÅr(AktørIdEntitet aktørId, String arbeidsgiverIdent, int år, Ytelsetype ytelsetype) {
        var query = entityManager.createQuery(
                "FROM InntektsmeldingEntitet where aktørId = :brukerAktørId and ytelsetype = :ytelsetype and arbeidsgiverIdent = :arbeidsgiverIdent and EXTRACT(YEAR FROM startDato) = :år order by opprettetTidspunkt desc",
                InntektsmeldingEntitet.class)
            .setParameter("brukerAktørId", aktørId)
            .setParameter("arbeidsgiverIdent", arbeidsgiverIdent)
            .setParameter("ytelsetype", ytelsetype)
            .setParameter("år", år);

        return query.getResultList();
    }

    public long tellAntallInntektsmeldinger() {
        var query = entityManager.createQuery("SELECT COUNT(i) FROM InntektsmeldingEntitet i", Long.class);
        return query.getSingleResult();
    }

    public long tellAntallOmsorgspengerRefusjonInntektsmeldinger() {
        var query = entityManager.createQuery(
                "SELECT COUNT(i) FROM InntektsmeldingEntitet i WHERE i.inntektsmeldingType = :type", Long.class)
            .setParameter("type", InntektsmeldingType.OMSORGSPENGER_REFUSJON);
        return query.getSingleResult();
    }

    public long tellAntallUtledetOmsorgspengerRefusjonInntektsmeldinger() {
        var query = entityManager.createQuery(
                "SELECT COUNT(i) FROM InntektsmeldingEntitet i WHERE i.ytelsetype = :ytelsetype AND i.månedRefusjon IS NOT NULL", Long.class)
            .setParameter("ytelsetype", Ytelsetype.OMSORGSPENGER);
        return query.getSingleResult();
    }

    public long tellAntallUtledetOmsorgspengerRefusjonInntektsmeldingerFraForespørsel() {
        var query = entityManager.createQuery(
                "SELECT COUNT(i) FROM InntektsmeldingEntitet i WHERE i.forespørsel.forespørselType = :forespørselType", Long.class)
            .setParameter("forespørselType", ForespørselType.OMSORGSPENGER_REFUSJON);
        return query.getSingleResult();
    }
}
