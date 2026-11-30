package no.nav.familie.inntektsmelding.imapi.inntektsmelding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import no.nav.familie.inntektsmelding.database.JpaExtension;
import no.nav.familie.inntektsmelding.forespørsel.modell.ForespørselRepository;
import no.nav.familie.inntektsmelding.forespørsel.tjenester.ForespørselBehandlingTjeneste;
import no.nav.familie.inntektsmelding.imdialog.modell.InntektsmeldingEntitet;
import no.nav.familie.inntektsmelding.imdialog.modell.InntektsmeldingRepository;
import no.nav.familie.inntektsmelding.imdialog.modell.KontaktpersonEntitet;
import no.nav.familie.inntektsmelding.integrasjoner.person.PersonIdent;
import no.nav.familie.inntektsmelding.integrasjoner.person.PersonTjeneste;
import no.nav.familie.inntektsmelding.koder.ForespørselType;
import no.nav.familie.inntektsmelding.koder.InntektsmeldingType;
import no.nav.familie.inntektsmelding.koder.Ytelsetype;
import no.nav.familie.inntektsmelding.typer.entitet.AktørIdEntitet;
import no.nav.k9.inntektsmelding.felles.OrganisasjonsnummerDto;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.HentInntektsmeldingerRequest;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.InntektsmeldingDto;
import no.nav.vedtak.felles.testutilities.db.EntityManagerAwareTest;

@ExtendWith(JpaExtension.class)
class InntektsmeldingApiTjenesteTest extends EntityManagerAwareTest {

    private static final AktørIdEntitet AKTØR_ID = new AktørIdEntitet("9999999999999");
    private static final String ORGNR = "999999999";
    private static final LocalDate START_DATO = LocalDate.now();
    private static final Ytelsetype YTELSETYPE = Ytelsetype.PLEIEPENGER_SYKT_BARN;

    private InntektsmeldingRepository inntektsmeldingRepository;
    private ForespørselRepository forespørselRepository;
    private InntektsmeldingApiTjeneste tjeneste;

    @BeforeEach
    void setUp() {
        inntektsmeldingRepository = new InntektsmeldingRepository(getEntityManager());
        forespørselRepository = new ForespørselRepository(getEntityManager());
        var forespørselBehandlingTjeneste = mock(ForespørselBehandlingTjeneste.class);
        when(forespørselBehandlingTjeneste.hentForespørsel(any())).thenAnswer(inv -> forespørselRepository.hentForespørsel(inv.getArgument(0)));
        var personTjeneste = mock(PersonTjeneste.class);
        when(personTjeneste.finnPersonIdentForAktørId(any())).thenReturn(new PersonIdent("12345678910"));
        tjeneste = new InntektsmeldingApiTjeneste(inntektsmeldingRepository, forespørselBehandlingTjeneste, personTjeneste);
    }

    @Test
    void skal_holde_tilbake_rader_etter_første_ferske_loepenr_ved_henting_på_forespørsel() {
        var forespørselUuid = forespørselRepository.lagreForespørsel(START_DATO, YTELSETYPE, AKTØR_ID.getAktørId(), ORGNR, "saksnummer1",
            ForespørselType.BESTILT_AV_FAGSYSTEM, START_DATO, null);
        var gammel = lagreInntektsmelding(forespørselUuid, LocalDateTime.now().minusMinutes(2));
        lagreInntektsmelding(forespørselUuid, LocalDateTime.now());
        lagreInntektsmelding(forespørselUuid, LocalDateTime.now().minusMinutes(1));
        getEntityManager().clear();

        var gammelEntitet = inntektsmeldingRepository.hentInntektsmelding(gammel);
        var fraLoepenr = gammelEntitet.getLoepenr() - 1;
        getEntityManager().clear();

        var resultat = tjeneste.hentInntektsmeldinger(
            new HentInntektsmeldingerRequest(new OrganisasjonsnummerDto(ORGNR), null, null, forespørselUuid, null, null, fraLoepenr, null));

        assertThat(resultat).extracting(InntektsmeldingDto::loepenr).containsExactly(gammelEntitet.getLoepenr());
    }

    private Long lagreInntektsmelding(UUID forespørselUuid, LocalDateTime opprettetTidspunkt) {
        var im = InntektsmeldingEntitet.builder()
            .medAktørId(AKTØR_ID)
            .medKontaktperson(new KontaktpersonEntitet("Testy test", "999999999"))
            .medYtelsetype(YTELSETYPE)
            .medMånedInntekt(BigDecimal.valueOf(4000))
            .medStartDato(START_DATO)
            .medArbeidsgiverIdent(ORGNR)
            .medInntektsmeldingType(InntektsmeldingType.ORDINÆR)
            .medForespørsel(forespørselRepository.hentForespørsel(forespørselUuid).orElseThrow())
            .build();
        var id = inntektsmeldingRepository.lagreInntektsmelding(im);
        getEntityManager().createNativeQuery("UPDATE INNTEKTSMELDING SET OPPRETTET_TID = :tid WHERE ID = :id")
            .setParameter("tid", opprettetTidspunkt)
            .setParameter("id", id)
            .executeUpdate();
        return id;
    }
}
