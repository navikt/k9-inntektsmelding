package no.nav.familie.inntektsmelding.forespørsel.modell;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import no.nav.familie.inntektsmelding.koder.ForespørselStatus;
import no.nav.familie.inntektsmelding.koder.ForespørselType;
import no.nav.familie.inntektsmelding.koder.Ytelsetype;
import no.nav.familie.inntektsmelding.typer.dto.OrganisasjonsnummerDto;
import no.nav.familie.inntektsmelding.typer.dto.PeriodeDto;
import no.nav.familie.inntektsmelding.typer.dto.SaksnummerDto;
import no.nav.familie.inntektsmelding.typer.entitet.AktørIdEntitet;
import no.nav.familie.inntektsmelding.utils.LoepenrSynlighet;

@Dependent
public class ForespørselRepository {

    private EntityManager entityManager;
    private static final Logger LOG = LoggerFactory.getLogger(ForespørselRepository.class);

    public ForespørselRepository() {
    }

    @Inject
    public ForespørselRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public UUID lagreForespørsel(LocalDate skjæringstidspunkt,
                                 Ytelsetype ytelsetype,
                                 String aktørId,
                                 String orgnummer,
                                 String saksnummer,
                                 ForespørselType forespørselType,
                                 LocalDate førsteUttaksdato,
                                 List<PeriodeDto> etterspurtePerioder) {
        var forespørselEntitet = ForespørselMapper.mapForespørsel(orgnummer, skjæringstidspunkt, aktørId, ytelsetype, saksnummer, forespørselType, førsteUttaksdato, etterspurtePerioder);
        LOG.info("ForespørselRepository: lagrer forespørsel entitet: {}", forespørselEntitet);
        entityManager.persist(forespørselEntitet);
        entityManager.flush();
        return forespørselEntitet.getUuid();
    }

    public void oppdaterOppgaveId(UUID forespørselUUID, String oppgaveId) {
        var forespørselOpt = hentForespørsel(forespørselUUID);
        if (forespørselOpt.isPresent()) {
            var forespørsel = forespørselOpt.get();
            forespørsel.setOppgaveId(oppgaveId);
            entityManager.merge(forespørsel);
            entityManager.flush();
        }
    }

    public void oppdaterArbeidsgiverNotifikasjonSakId(UUID forespørselUUID, String arbeidsgiverNotifikasjonSakId) {
        var forespørselOpt = hentForespørsel(forespørselUUID);
        if (forespørselOpt.isPresent()) {
            var forespørsel = forespørselOpt.get();
            forespørsel.setArbeidsgiverNotifikasjonSakId(arbeidsgiverNotifikasjonSakId);
            entityManager.merge(forespørsel);
            entityManager.flush();
        }
    }

    public void oppdaterDialogportenUuid(UUID forespørselUuid, UUID dialogportenUuid) {
        var forespørselOpt = hentForespørsel(forespørselUuid);
        if (forespørselOpt.isPresent()) {
            LOG.info("Oppdaterer forespørsel {} med dialogportenUuid {}", forespørselUuid, dialogportenUuid);
            var forespørsel = forespørselOpt.get();
            forespørsel.setDialogportenUuid(dialogportenUuid);
            entityManager.merge(forespørsel);
            entityManager.flush();
        } else {
            LOG.info("Finner ikke forespørsel med id {}", forespørselUuid);
        }
    }

    public Optional<ForespørselEntitet> hentForespørsel(UUID uuid) {
        var query = entityManager.createQuery("FROM ForespørselEntitet where uuid = :foresporselUUID", ForespørselEntitet.class)
            .setParameter("foresporselUUID", uuid);

        var resultList = query.getResultList();
        if (resultList.isEmpty()) {
            return Optional.empty();
        } else if (resultList.size() > 1) {
            throw new IllegalStateException("Forventet å finne kun en forespørsel for oppgitt uuid " + uuid);
        } else {
            return Optional.of(resultList.getFirst());
        }
    }

    public void ferdigstillForespørsel(String arbeidsgiverNotifikasjonSakId) {
        var query = entityManager.createQuery("FROM ForespørselEntitet where sakId = :SAK_ID", ForespørselEntitet.class)
            .setParameter("SAK_ID", arbeidsgiverNotifikasjonSakId);
        var resultList = query.getResultList();

        resultList.forEach(forespørsel -> {
            forespørsel.setStatus(ForespørselStatus.FERDIG);
            entityManager.merge(forespørsel);
        });
        entityManager.flush();
    }

    public void settForespørselTilUtgått(String arbeidsgiverNotifikasjonSakId) {
        var query = entityManager.createQuery("FROM ForespørselEntitet where sakId = :SAK_ID", ForespørselEntitet.class)
            .setParameter("SAK_ID", arbeidsgiverNotifikasjonSakId);
        var resultList = query.getResultList();

        resultList.forEach(forespørsel -> {
            forespørsel.setStatus(ForespørselStatus.UTGÅTT);
            entityManager.merge(forespørsel);
        });
        entityManager.flush();
    }


    public List<ForespørselEntitet> hentForespørsler(SaksnummerDto saksnummer) {
        var query = entityManager.createQuery("FROM ForespørselEntitet f where saksnummer = :saksnummer", ForespørselEntitet.class)
            .setParameter("saksnummer", saksnummer.saksnr());
        return query.getResultList();
    }

    public List<ForespørselEntitet> finnÅpenForespørsel(SaksnummerDto saksnummer) {
        var query = entityManager.createQuery("FROM ForespørselEntitet where status=:status " + "and saksnummer=:saksnummer",
                ForespørselEntitet.class)
            .setParameter("saksnummer", saksnummer.saksnr())
            .setParameter("status", ForespørselStatus.UNDER_BEHANDLING);
        return query.getResultList();
    }

    public List<ForespørselEntitet> finnForespørslerForAktørId(AktørIdEntitet aktørId, Ytelsetype ytelsetype) {
        var query = entityManager.createQuery("FROM ForespørselEntitet where aktørId=:aktørId "
                    + "and status !=:utgått and ytelseType=:ytelseType",
                ForespørselEntitet.class)
            .setParameter("aktørId", aktørId)
            .setParameter("utgått", ForespørselStatus.UTGÅTT)
            .setParameter("ytelseType", ytelsetype);
        return query.getResultList();
    }

    public List<ForespørselEntitet> finnAlleForespørsler(AktørIdEntitet aktørId, Ytelsetype ytelsetype, String orgnr) {
        var query = entityManager.createQuery("FROM ForespørselEntitet where aktørId=:aktørId "
                    + "and ytelseType=:ytelseType and organisasjonsnummer=:orgnr",
                ForespørselEntitet.class)
            .setParameter("aktørId", aktørId)
            .setParameter("ytelseType", ytelsetype)
            .setParameter("orgnr", orgnr);
        return query.getResultList();
    }

    public void oppdaterForespørselMedNyeEtterspurtePerioder(UUID forespørselUuid, List<PeriodeDto> etterspurtePerioder) {
        var forespørselOpt = hentForespørsel(forespørselUuid);
        if (forespørselOpt.isPresent()) {
            var forespørsel = forespørselOpt.get();
            forespørsel.setEtterspurtePerioder(etterspurtePerioder);
            entityManager.merge(forespørsel);
            entityManager.flush();
        } else {
            throw new IllegalStateException("Forventet å finne en forespørsel for oppgitt uuid " + forespørselUuid);
        }
    }

    public long tellForespørslerMedStatus(LocalDate fraDato, LocalDate tilDato, ForespørselStatus status) {
        var query = entityManager.createQuery("""
                SELECT COUNT(f) FROM ForespørselEntitet f
                WHERE f.opprettetTidspunkt >= :fraDato
                  AND f.opprettetTidspunkt < :tilDato
                  AND f.status = :status
                """, Long.class)
            .setParameter("fraDato", fraDato.atStartOfDay())
            .setParameter("tilDato", tilDato.plusDays(1).atStartOfDay())
            .setParameter("status", status);
        return query.getSingleResult();
    }

    @SuppressWarnings("unchecked")
    public List<Object[]> hentDagerTilLukkingFordeling(LocalDate fraDato, LocalDate tilDato) {
        var query = entityManager.createNativeQuery("""
                SELECT CAST(endret_tid AS DATE) - CAST(opprettet_tid AS DATE) AS antall_dager,
                       COUNT(*) AS antall_forespoersler
                FROM forespoersel
                WHERE opprettet_tid >= :fraDato
                  AND opprettet_tid < :tilDato
                  AND status = 'FERDIG'
                GROUP BY 1
                ORDER BY 1
                """)
            .setParameter("fraDato", fraDato.atStartOfDay())
            .setParameter("tilDato", tilDato.plusDays(1).atStartOfDay());
        return query.getResultList();
    }

    public List<ForespørselEntitet> hentForespørslerFraFilter(String orgnr,
                                                              AktørIdEntitet aktørId,
                                                              ForespørselStatus status,
                                                              Ytelsetype ytelseType,
                                                              LocalDate fom,
                                                              LocalDate tom,
                                                              Long fraLoepenr) {
        var cb = entityManager.getCriteriaBuilder();
        var cq = cb.createQuery(ForespørselEntitet.class);
        var root = cq.from(ForespørselEntitet.class);

        var predicates = new ArrayList<Predicate>();
        predicates.add(cb.equal(root.get("organisasjonsnummer"), Objects.requireNonNull(orgnr)));
        if (aktørId != null) {
            predicates.add(cb.equal(root.get("aktørId"), aktørId));
        }
        if (status != null) {
            predicates.add(cb.equal(root.get("status"), status));
        }
        if (ytelseType != null) {
            predicates.add(cb.equal(root.get("ytelseType"), ytelseType));
        }
        if (fraLoepenr != null) {
            // fom/tom ignoreres når løpenummer brukes som cursor, ellers kan rader hoppes over permanent
            predicates.add(cb.greaterThan(root.get("loepenr"), fraLoepenr));

            // Øvre grense: første løpenummer som er for ferskt. Rader etter den holdes tilbake, slik at cursoren ikke kan passere den.
            var førsteFerske = cq.subquery(Long.class);
            var subRoot = førsteFerske.from(ForespørselEntitet.class);
            var subPredicates = new ArrayList<Predicate>();
            subPredicates.add(cb.equal(subRoot.get("organisasjonsnummer"), orgnr));
            if (aktørId != null) {
                subPredicates.add(cb.equal(subRoot.get("aktørId"), aktørId));
            }
            if (ytelseType != null) {
                subPredicates.add(cb.equal(subRoot.get("ytelseType"), ytelseType));
            }
            subPredicates.add(cb.greaterThan(subRoot.get("loepenr"), fraLoepenr));
            subPredicates.add(cb.greaterThanOrEqualTo(subRoot.get("opprettetTidspunkt"), LoepenrSynlighet.synlighetsgrense()));
            førsteFerske.select(cb.min(subRoot.get("loepenr"))).where(subPredicates.toArray(new Predicate[0]));
            predicates.add(cb.lessThan(root.get("loepenr"), cb.coalesce(førsteFerske, Long.MAX_VALUE)));

            cq.orderBy(cb.asc(root.get("loepenr")));
        } else {
            if (fom != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("opprettetTidspunkt"), fom.atStartOfDay()));
            }
            if (tom != null) {
                predicates.add(cb.lessThan(root.get("opprettetTidspunkt"), tom.plusDays(1).atStartOfDay()));
            }
            cq.orderBy(cb.asc(root.get("opprettetTidspunkt")));
        }
        cq.where(predicates.toArray(new Predicate[0]));

        var query = entityManager.createQuery(cq);
        query.setMaxResults(1001);
        var result = query.getResultList();
        if (result.size() == 1001) {
            LOG.warn("Hentet 1000 forespørsler for orgnr {}, men det finnes flere forespørsler som ikke er hentet ut", OrganisasjonsnummerDto.masker(orgnr));
            var redusertListe = new ArrayList<>(result);
            redusertListe.removeLast();
            return redusertListe;
        }
        return result;
    }
}
