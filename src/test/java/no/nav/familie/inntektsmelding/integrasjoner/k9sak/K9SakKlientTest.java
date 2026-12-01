package no.nav.familie.inntektsmelding.integrasjoner.k9sak;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import no.nav.familie.inntektsmelding.koder.Ytelsetype;
import no.nav.familie.inntektsmelding.typer.dto.SaksnummerDto;
import no.nav.k9.kodeverk.behandling.FagsakYtelseType;
import no.nav.k9.sak.kontrakt.k9inntektsmelding.FinnSakerDto;
import no.nav.k9.sak.typer.AktørId;
import no.nav.vedtak.exception.IntegrasjonException;
import no.nav.vedtak.exception.TekniskException;
import no.nav.vedtak.felles.integrasjon.rest.RestClient;
import no.nav.vedtak.felles.integrasjon.rest.RestRequest;
import tools.jackson.core.JacksonException;

@ExtendWith(MockitoExtension.class)
class K9SakKlientTest {

    private static final String OBJECT_RESPONSE = """
        {"saksnummer":"ABC12","ytelseType":{"kode":"PSB","kodeverk":"FAGSAK_YTELSE"},"aktørId":"1234567890123","gyldigPeriode":{"fom":"2026-01-01","tom":"2026-02-01"},"søknadsperioder":[{"fom":"2026-01-01","tom":"2026-01-10"}],"venterForTidligSøknad":false}
        """;
    private static final String STRING_RESPONSE = """
        {"saksnummer":"ABC12","ytelseType":"PSB","aktørId":"1234567890123","gyldigPeriode":{"fom":"2026-01-01","tom":"2026-02-01"},"søknadsperioder":[{"fom":"2026-01-01","tom":"2026-01-10"}],"venterForTidligSøknad":false}
        """;

    @Mock
    private RestClient restClient;

    private K9SakKlient k9SakKlient;

    @BeforeEach
    void setUp() {
        k9SakKlient = new K9SakKlient(restClient);
    }

    @ParameterizedTest
    @MethodSource("singleResponseBodies")
    void deserialiserer_fagsak_fra_objekt_og_strengformat(String response) {
        when(restClient.send(any(RestRequest.class), eq(String.class))).thenReturn(response);

        FinnSakerDto result = k9SakKlient.hentFagsakInfo(new SaksnummerDto("ABC12"));

        assertFagsak(result, "ABC12");
        verify(restClient).send(any(RestRequest.class), eq(String.class));
    }

    @ParameterizedTest
    @MethodSource("singleResponseBodies")
    void deserialiserer_liste_fra_objekt_og_strengformat(String response) {
        var secondResponse = response.replace("\"saksnummer\":\"ABC12\"", "\"saksnummer\":\"DEF34\"");
        when(restClient.send(any(RestRequest.class), eq(String.class))).thenReturn("[" + response + "," + secondResponse + "]");

        var result = k9SakKlient.hentFagsakInfo(Ytelsetype.PLEIEPENGER_SYKT_BARN, new AktørId("1234567890123"));

        assertThat(result).hasSize(2);
        assertFagsak(result.get(0), "ABC12");
        assertFagsak(result.get(1), "DEF34");
        verify(restClient).send(any(RestRequest.class), eq(String.class));
    }

    @Test
    void returnerer_null_for_tom_singelrespons() {
        when(restClient.send(any(RestRequest.class), eq(String.class))).thenReturn(null);

        assertThat(k9SakKlient.hentFagsakInfo(new SaksnummerDto("ABC12"))).isNull();
    }

    @Test
    void returnerer_tom_liste() {
        when(restClient.send(any(RestRequest.class), eq(String.class))).thenReturn("[]");

        assertThat(k9SakKlient.hentFagsakInfo(Ytelsetype.PLEIEPENGER_SYKT_BARN, new AktørId("1234567890123"))).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("invalidResponses")
    void pakker_jacksonfeil_for_begge_metoder(boolean listResponse, String json) {
        when(restClient.send(any(RestRequest.class), eq(String.class))).thenReturn(listResponse ? "[" + json + "]" : json);

        assertThatThrownBy(() -> callClient(listResponse))
            .isInstanceOf(TekniskException.class)
            .hasCauseInstanceOf(JacksonException.class);
    }

    @ParameterizedTest
    @MethodSource("operationModes")
    void videresender_integrasjonsexception_uendret(boolean listResponse) {
        var exception = new IntegrasjonException("K9-12345", "syntetisk feil");
        when(restClient.send(any(RestRequest.class), eq(String.class))).thenThrow(exception);

        assertThatThrownBy(() -> callClient(listResponse)).isSameAs(exception);
    }

    private Object callClient(boolean listResponse) {
        if (listResponse) {
            return k9SakKlient.hentFagsakInfo(Ytelsetype.PLEIEPENGER_SYKT_BARN, new AktørId("1234567890123"));
        }
        return k9SakKlient.hentFagsakInfo(new SaksnummerDto("ABC12"));
    }

    private static void assertFagsak(FinnSakerDto result, String saksnummer) {
        assertThat(result.saksnummer().getVerdi()).isEqualTo(saksnummer);
        assertThat(result.ytelseType()).isEqualTo(FagsakYtelseType.PLEIEPENGER_SYKT_BARN);
        assertThat(result.aktørId()).isEqualTo(new AktørId("1234567890123"));
        assertThat(result.gyldigPeriode().getFom()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(result.gyldigPeriode().getTom()).isEqualTo(LocalDate.of(2026, 2, 1));
        assertThat(result.søknadsperioder()).hasSize(1);
        assertThat(result.søknadsperioder().get(0).getFom()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(result.søknadsperioder().get(0).getTom()).isEqualTo(LocalDate.of(2026, 1, 10));
        assertThat(result.venterForTidligSøknad()).isFalse();
    }

    private static Stream<String> singleResponseBodies() {
        return Stream.of(OBJECT_RESPONSE, STRING_RESPONSE);
    }

    private static Stream<Arguments> invalidResponses() {
        var unknownCode = OBJECT_RESPONSE.replace("\"kode\":\"PSB\"", "\"kode\":\"UNKNOWN\"");
        return Stream.of(
            Arguments.of(false, "{"),
            Arguments.of(true, "{"),
            Arguments.of(false, unknownCode),
            Arguments.of(true, unknownCode));
    }

    private static Stream<Boolean> operationModes() {
        return Stream.of(false, true);
    }
}
