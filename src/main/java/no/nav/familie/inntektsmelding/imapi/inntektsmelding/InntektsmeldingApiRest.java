package no.nav.familie.inntektsmelding.imapi.inntektsmelding;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import no.nav.familie.inntektsmelding.integrasjoner.person.PersonIdent;
import no.nav.familie.inntektsmelding.integrasjoner.person.PersonInfo;
import no.nav.familie.inntektsmelding.integrasjoner.person.PersonTjeneste;
import no.nav.familie.inntektsmelding.server.auth.api.AutentisertMedAzure;
import no.nav.familie.inntektsmelding.server.auth.api.Tilgangskontrollert;
import no.nav.familie.inntektsmelding.server.tilgangsstyring.Tilgang;
import no.nav.familie.inntektsmelding.typer.dto.OrganisasjonsnummerDto;
import no.nav.k9.inntektsmelding.felles.FeilInfo;
import no.nav.k9.inntektsmelding.felles.FeilkodeDto;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.HentInntektsmeldingerRequest;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.HentInntektsmeldingerResponse;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.InntektsmeldingDto;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.SendInntektsmeldingRequest;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.SendInntektsmeldingResponse;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.SendRefusjonOmsorgspengerRequest;
import no.nav.k9.inntektsmelding.imapi.inntektsmelding.SendRefusjonOmsorgspengerResponse;

@AutentisertMedAzure
@ApplicationScoped
@Transactional
@Path(InntektsmeldingApiRest.BASE_PATH)
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class InntektsmeldingApiRest {
    public static final String BASE_PATH = "/imapi/inntektsmelding";
    private static final Logger LOG = LoggerFactory.getLogger(InntektsmeldingApiRest.class);

    private InntektsmeldingApiTjeneste inntektsmeldingApiTjeneste;
    private InntektsmeldingApiMottakTjeneste mottakTjeneste;
    private PersonTjeneste personTjeneste;
    private Tilgang tilgang;

    InntektsmeldingApiRest() {
        // CDI
    }

    @Inject
    public InntektsmeldingApiRest(InntektsmeldingApiTjeneste inntektsmeldingApiTjeneste,
                                  InntektsmeldingApiMottakTjeneste mottakTjeneste,
                                  PersonTjeneste personTjeneste,
                                  Tilgang tilgang) {
        this.inntektsmeldingApiTjeneste = inntektsmeldingApiTjeneste;
        this.mottakTjeneste = mottakTjeneste;
        this.personTjeneste = personTjeneste;
        this.tilgang = tilgang;
    }

    @GET
    @Path("/hent/{inntektsmeldingUuid}")
    @Tilgangskontrollert
    public Response hentInntektsmelding(@NotNull @Valid @PathParam("inntektsmeldingUuid") UUID inntektsmeldingUuid) {
        tilgang.sjekkErSystembruker();
        Optional<InntektsmeldingDto> im = inntektsmeldingApiTjeneste.hentInntektsmelding(inntektsmeldingUuid);
        if (im.isEmpty()) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }
        return Response.ok(im.get()).build();
    }

    @POST
    @Path("/hent/inntektsmeldinger")
    @Tilgangskontrollert
    public Response hentInntektsmeldinger(@NotNull @Valid HentInntektsmeldingerRequest request) {
        tilgang.sjekkErSystembruker();
        List<InntektsmeldingDto> inntektsmeldinger = inntektsmeldingApiTjeneste.hentInntektsmeldinger(request);
        return Response.ok(new HentInntektsmeldingerResponse(inntektsmeldinger)).build();
    }

    @POST
    @Path("/send-inntektsmelding")
    @Tilgangskontrollert
    public SendInntektsmeldingResponse sendInntektsmelding(@NotNull @Valid SendInntektsmeldingRequest request) {
        tilgang.sjekkErSystembruker();

        if (!tilgang.harArbeidsforholdIBedriften(new PersonIdent(request.fødselsnummer().fnr()), new OrganisasjonsnummerDto(request.organisasjonsnummer().orgnr()), request.startdato())) {
            LOG.info("Avviser inntektsmelding for forespørselUuid {}. Arbeidstaker har ikke arbeidsforhold i bedriften.", request.foresporselUuid());
            return new SendInntektsmeldingResponse(false, null, manglerArbeidsforhold(request.foresporselUuid().toString()));
        }

        PersonInfo personInfo = personTjeneste.hentPersonFraIdent(new PersonIdent(request.fødselsnummer().fnr()));

        if (personInfo == null || personInfo.aktørId() == null) {
            LOG.error("Finner ikke aktørId for fødselsnummer.");
            return new SendInntektsmeldingResponse(false, null,
                new FeilInfo(FeilkodeDto.INGEN_AKTØR_ID,
                    "Finner ikke informasjon for fødselsnummer. Sjekk at fødselsnummer er korrekt",
                    request.foresporselUuid().toString()));
        }
        return mottakTjeneste.mottaInntektsmelding(request, personInfo);
    }

    @POST
    @Path("/send-refusjonskrav-omsorgspenger")
    @Tilgangskontrollert
    public SendRefusjonOmsorgspengerResponse sendRefusjonskravOmsorgspenger(@NotNull @Valid SendRefusjonOmsorgspengerRequest request) {
        tilgang.sjekkErSystembruker();

        if (!tilgang.harArbeidsforholdIBedriften(new PersonIdent(request.fødselsnummer().fnr()), new OrganisasjonsnummerDto(request.organisasjonsnummer().orgnr()), request.startdato())) {
            LOG.info("Avviser refusjonskrav for omsorgspenger. Arbeidstaker har ikke arbeidsforhold i bedriften.");
            return new SendRefusjonOmsorgspengerResponse(false, null, manglerArbeidsforhold(null));
        }

        PersonInfo personInfo = personTjeneste.hentPersonFraIdent(new PersonIdent(request.fødselsnummer().fnr()));

        if (personInfo == null || personInfo.aktørId() == null) {
            LOG.error("Finner ikke aktørId for fødselsnummer.");
            return new SendRefusjonOmsorgspengerResponse(false, null,
                new FeilInfo(FeilkodeDto.INGEN_AKTØR_ID,
                    "Finner ikke informasjon for fødselsnummer. Sjekk at fødselsnummer er korrekt",
                    null));
        }
        return mottakTjeneste.mottaInntektsmeldingForOmsorgspengerRefusjon(request, personInfo);
    }

    private static FeilInfo manglerArbeidsforhold(String referanseId) {
        return new FeilInfo(FeilkodeDto.MANGLER_ARBEIDSFORHOLD,
            "Arbeidstaker har ikke et aktivt arbeidsforhold i organisasjonen på startdato",
            referanseId);
    }

}
