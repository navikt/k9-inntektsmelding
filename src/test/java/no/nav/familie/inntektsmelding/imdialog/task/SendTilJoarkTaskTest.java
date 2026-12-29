package no.nav.familie.inntektsmelding.imdialog.task;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import no.nav.familie.inntektsmelding.imdialog.modell.InntektsmeldingEntitet;
import no.nav.familie.inntektsmelding.imdialog.tjenester.InntektsmeldingTjeneste;
import no.nav.familie.inntektsmelding.integrasjoner.dokgen.K9DokgenTjeneste;
import no.nav.familie.inntektsmelding.integrasjoner.joark.JoarkTjeneste;
import no.nav.familie.inntektsmelding.koder.InntektsmeldingStatus;
import no.nav.vedtak.felles.prosesstask.api.ProsessTaskData;
import no.nav.vedtak.felles.prosesstask.api.ProsessTaskTjeneste;

@ExtendWith(MockitoExtension.class)
class SendTilJoarkTaskTest {

    private static final int IM_ID = 1;
    private static final String SAKSNUMMER = "SAK123";
    private static final byte[] PDF = {1};

    @Mock
    private InntektsmeldingTjeneste inntektsmeldingTjeneste;
    @Mock
    private InntektsmeldingXMLTjeneste inntektsmeldingXMLTjeneste;
    @Mock
    private K9DokgenTjeneste k9DokgenTjeneste;
    @Mock
    private JoarkTjeneste joarkTjeneste;
    @Mock
    private ProsessTaskTjeneste prosessTaskTjeneste;
    @Mock
    private InntektsmeldingEntitet inntektsmelding;

    private SendTilJoarkTask task;
    private final UUID imUuid = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        task = new SendTilJoarkTask(inntektsmeldingTjeneste, inntektsmeldingXMLTjeneste, k9DokgenTjeneste, joarkTjeneste, prosessTaskTjeneste);
        when(inntektsmeldingTjeneste.hentInntektsmelding(IM_ID)).thenReturn(inntektsmelding);
        when(inntektsmelding.getUuid()).thenReturn(imUuid);
        when(inntektsmeldingXMLTjeneste.lagXMLAvInntektsmelding(inntektsmelding)).thenReturn("XML");
        when(k9DokgenTjeneste.mapDataOgGenererPdf(inntektsmelding)).thenReturn(PDF);
    }

    @Test
    void journalfører_etter_at_status_og_statistikktask_er_lagret() {
        task.doTask(lagTaskdata());

        var rekkefølge = inOrder(inntektsmeldingTjeneste, prosessTaskTjeneste, joarkTjeneste);
        rekkefølge.verify(inntektsmeldingTjeneste).oppdaterInntektsmeldingStatus(imUuid, InntektsmeldingStatus.GODKJENT);
        rekkefølge.verify(prosessTaskTjeneste).lagre(any(ProsessTaskData.class));
        rekkefølge.verify(joarkTjeneste).journalførInntektsmelding("XML", inntektsmelding, PDF, SAKSNUMMER);
    }

    @Test
    void journalfører_ikke_når_statusoppdatering_feiler() {
        doThrow(new IllegalArgumentException("Kan ikke endre status fra UTDATERT til GODKJENT"))
            .when(inntektsmeldingTjeneste).oppdaterInntektsmeldingStatus(imUuid, InntektsmeldingStatus.GODKJENT);

        assertThrows(IllegalArgumentException.class, () -> task.doTask(lagTaskdata()));

        verifyNoInteractions(joarkTjeneste);
    }

    private static ProsessTaskData lagTaskdata() {
        var taskdata = ProsessTaskData.forProsessTask(SendTilJoarkTask.class);
        taskdata.setSaksnummer(SAKSNUMMER);
        taskdata.setProperty(SendTilJoarkTask.KEY_INNTEKTSMELDING_ID, String.valueOf(IM_ID));
        taskdata.setProperty(SendTilJoarkTask.KEY_YTELSE_TYPE, "PLEIEPENGER_SYKT_BARN");
        return taskdata;
    }
}
