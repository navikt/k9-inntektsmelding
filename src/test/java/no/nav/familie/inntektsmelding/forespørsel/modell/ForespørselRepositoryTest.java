package no.nav.familie.inntektsmelding.forespørsel.modell;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import no.nav.familie.inntektsmelding.database.JpaExtension;
import no.nav.familie.inntektsmelding.koder.ForespørselType;
import no.nav.familie.inntektsmelding.koder.Ytelsetype;
import no.nav.familie.inntektsmelding.typer.dto.PeriodeDto;
import no.nav.vedtak.felles.testutilities.db.EntityManagerAwareTest;

@ExtendWith(JpaExtension.class)
class ForespørselRepositoryTest extends EntityManagerAwareTest {

    private ForespørselRepository forespørselRepository;

    @BeforeEach
    void setUp() {
        this.forespørselRepository = new ForespørselRepository(getEntityManager());
    }

    @Test
    void skal_teste_at_forespørsel_lagres_uten_første_uttak() {
        var uuid = forespørselRepository.lagreForespørsel(LocalDate.now(),
            Ytelsetype.PLEIEPENGER_SYKT_BARN,
            "9999999999999",
            "999999999",
            "123",
            ForespørselType.BESTILT_AV_FAGSYSTEM, null, null);

        var hentet = forespørselRepository.hentForespørsel(uuid).orElse(null);

        assertThat(hentet).isNotNull();
        assertThat(hentet.getSkjæringstidspunkt()).isEqualTo(LocalDate.now());
        assertThat(hentet.getOrganisasjonsnummer()).isEqualTo("999999999");
        assertThat(hentet.getAktørId().getAktørId()).isEqualTo("9999999999999");
        assertThat(hentet.getYtelseType()).isEqualTo(Ytelsetype.PLEIEPENGER_SYKT_BARN);
        assertThat(hentet.getSaksnummer().get()).isEqualTo("123");
        assertThat(hentet.getFørsteUttaksdato()).isEmpty();
        assertThat(hentet.getEtterspurtePerioder()).isEmpty();
    }

    @Test
    void skal_teste_at_forespørsel_lagres_med_første_uttaksdato() {
        var uuid = forespørselRepository.lagreForespørsel(LocalDate.now(),
            Ytelsetype.PLEIEPENGER_SYKT_BARN,
            "9999999999999",
            "999999999",
            "123",
            ForespørselType.BESTILT_AV_FAGSYSTEM, LocalDate.now(), null);

        var hentet = forespørselRepository.hentForespørsel(uuid).orElse(null);

        assertThat(hentet).isNotNull();
        assertThat(hentet.getSkjæringstidspunkt()).isEqualTo(LocalDate.now());
        assertThat(hentet.getOrganisasjonsnummer()).isEqualTo("999999999");
        assertThat(hentet.getAktørId().getAktørId()).isEqualTo("9999999999999");
        assertThat(hentet.getYtelseType()).isEqualTo(Ytelsetype.PLEIEPENGER_SYKT_BARN);
        assertThat(hentet.getSaksnummer().get()).isEqualTo("123");
        assertThat(hentet.getFørsteUttaksdato()).isPresent();
        assertThat(hentet.getFørsteUttaksdato()).contains(LocalDate.now());
        assertThat(hentet.getEtterspurtePerioder()).isEmpty();
    }

    @Test
    void skal_teste_at_forespørsel_lagres_med_etterspurte_perioder() {
        var etterspurtPeriode = new PeriodeDto(LocalDate.now(), LocalDate.now().plusDays(10));
        var uuid = forespørselRepository.lagreForespørsel(LocalDate.now(),
            Ytelsetype.PLEIEPENGER_SYKT_BARN,
            "9999999999999",
            "999999999",
            "123",
            ForespørselType.BESTILT_AV_FAGSYSTEM, null, List.of(etterspurtPeriode));

        var hentet = forespørselRepository.hentForespørsel(uuid).orElse(null);

        assertThat(hentet).isNotNull();
        assertThat(hentet.getSkjæringstidspunkt()).isEqualTo(LocalDate.now());
        assertThat(hentet.getOrganisasjonsnummer()).isEqualTo("999999999");
        assertThat(hentet.getAktørId().getAktørId()).isEqualTo("9999999999999");
        assertThat(hentet.getYtelseType()).isEqualTo(Ytelsetype.PLEIEPENGER_SYKT_BARN);
        assertThat(hentet.getSaksnummer().get()).isEqualTo("123");
        assertThat(hentet.getFørsteUttaksdato()).isEmpty();
        assertThat(hentet.getEtterspurtePerioder()).isNotEmpty();
        assertThat(hentet.getEtterspurtePerioder()).hasSize(1);
        assertThat(hentet.getEtterspurtePerioder().get(0).fom()).isEqualTo(etterspurtPeriode.fom());
        assertThat(hentet.getEtterspurtePerioder().get(0).tom()).isEqualTo(etterspurtPeriode.tom());
    }

    @Test
    void skal_hente_på_loepenr_sortert_uten_datofilter_og_holde_tilbake_nye() {
        var orgnr = "888888888";
        var nyligEldre = lagreForespørsel(orgnr);
        var toDagerGammel = lagreForespørsel(orgnr);
        var akkuratOpprettet = lagreForespørsel(orgnr);
        settOpprettetTid(nyligEldre, LocalDateTime.now().minusMinutes(1));
        settOpprettetTid(toDagerGammel, LocalDateTime.now().minusDays(2));
        getEntityManager().clear();

        var fraLoepenr = forespørselRepository.hentForespørsel(nyligEldre).orElseThrow().getLoepenr() - 1;
        var iDag = LocalDate.now();

        var medLoepenr = forespørselRepository.hentForespørslerFraFilter(orgnr, null, null, null, iDag, iDag, fraLoepenr);
        var utenLoepenr = forespørselRepository.hentForespørslerFraFilter(orgnr, null, null, null, iDag, iDag, null);

        assertThat(medLoepenr).extracting(ForespørselEntitet::getUuid).containsExactly(nyligEldre, toDagerGammel);
        assertThat(utenLoepenr).extracting(ForespørselEntitet::getUuid).containsExactly(nyligEldre, akkuratOpprettet);
    }

    @Test
    void skal_holde_tilbake_rader_etter_første_ferske_loepenr_selv_om_de_er_gamle() {
        var orgnr = "777777777";
        var gammel = lagreForespørsel(orgnr);
        var fersk = lagreForespørsel(orgnr);
        var gammelMenHøyereLoepenr = lagreForespørsel(orgnr);
        settOpprettetTid(gammel, LocalDateTime.now().minusMinutes(2));
        settOpprettetTid(gammelMenHøyereLoepenr, LocalDateTime.now().minusMinutes(1));
        getEntityManager().clear();

        var fraLoepenr = forespørselRepository.hentForespørsel(gammel).orElseThrow().getLoepenr() - 1;
        var resultat = forespørselRepository.hentForespørslerFraFilter(orgnr, null, null, null, null, null, fraLoepenr);

        assertThat(resultat).extracting(ForespørselEntitet::getUuid).containsExactly(gammel);
    }

    @Test
    void skal_ikke_returnere_noe_når_første_loepenr_etter_cursor_er_ferskt() {
        var orgnr = "666666666";
        var fersk = lagreForespørsel(orgnr);
        var gammelMenHøyereLoepenr = lagreForespørsel(orgnr);
        settOpprettetTid(gammelMenHøyereLoepenr, LocalDateTime.now().minusMinutes(1));
        getEntityManager().clear();

        var fraLoepenr = forespørselRepository.hentForespørsel(fersk).orElseThrow().getLoepenr() - 1;
        var resultat = forespørselRepository.hentForespørslerFraFilter(orgnr, null, null, null, null, null, fraLoepenr);

        assertThat(resultat).isEmpty();
    }

    private UUID lagreForespørsel(String orgnr) {
        return forespørselRepository.lagreForespørsel(LocalDate.now(), Ytelsetype.PLEIEPENGER_SYKT_BARN, "9999999999999", orgnr, "123",
            ForespørselType.BESTILT_AV_FAGSYSTEM, null, null);
    }

    private void settOpprettetTid(UUID uuid, LocalDateTime opprettetTid) {
        getEntityManager().createNativeQuery("UPDATE FORESPOERSEL SET OPPRETTET_TID = :tid WHERE UUID = :uuid")
            .setParameter("tid", opprettetTid)
            .setParameter("uuid", uuid)
            .executeUpdate();
    }
}
