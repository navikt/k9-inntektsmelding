package no.nav.familie.inntektsmelding.integrasjoner.aareg;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import no.nav.familie.inntektsmelding.integrasjoner.aareg.dto.OpplysningspliktigArbeidsgiverDto;
import no.nav.familie.inntektsmelding.integrasjoner.person.PersonIdent;
import no.nav.familie.inntektsmelding.integrasjoner.person.PersonInfo;
import no.nav.vedtak.konfig.Tid;

@ApplicationScoped
public class ArbeidsforholdTjeneste {
    private AaregRestKlient aaregRestKlient;
    private static final Logger LOG = LoggerFactory.getLogger(ArbeidsforholdTjeneste.class);

    ArbeidsforholdTjeneste() {
        // CDI
    }

    @Inject
    public ArbeidsforholdTjeneste(AaregRestKlient aaregRestKlient) {
        this.aaregRestKlient = aaregRestKlient;
    }

    public boolean harJobbetHeleBeregningsperioden(PersonInfo personinfo, LocalDate skjæringstidspunkt, String orgnr) {
        var førsteDagIBeregningsperiode = skjæringstidspunkt.minusMonths(3).withDayOfMonth(1);
        return hentArbeidsforhold(personinfo.fødselsnummer(), skjæringstidspunkt, skjæringstidspunkt).stream()
            .filter(af -> af.organisasjonsnummer().equals(orgnr))
            .anyMatch(af -> af.ansettelsesperiode().fom().isBefore(førsteDagIBeregningsperiode));
    }

    public boolean harAktivtArbeidsforhold(PersonIdent ident, String orgnr, LocalDate dato) {
        return hentArbeidsforhold(ident, dato, dato).stream()
            .anyMatch(arbeidsforhold -> arbeidsforhold.erAktivIBedriftPåDato(orgnr, dato));
    }

    public List<ArbeidsforholdDto> hentArbeidsforhold(PersonIdent ident, LocalDate fom, LocalDate tom) {
        var aaregInfo = aaregRestKlient.finnArbeidsforholdForArbeidstaker(ident.getIdent(), fom, tom);
        if (aaregInfo == null) {
            LOG.info("Fant ingen arbeidsforhold for ident {} i tidsrommet [{}, {}]. Returnerer tom liste", ident, fom, tom);
            return Collections.emptyList();
        }
        LOG.info("Fant {} arbeidsforhold for ident {} i tidsrommet [{}, {}].", aaregInfo.size(), ident, fom, tom);
        return aaregInfo.stream()
            .filter(arb -> OpplysningspliktigArbeidsgiverDto.Type.ORGANISASJON.equals(arb.arbeidsgiver().type())) // Vi skal aldri behandle private arbeidsforhold i k9-inntektsmelding
            .map(arbeidsforhold -> new ArbeidsforholdDto(
                arbeidsforhold.arbeidsgiver().organisasjonsnummer(),
                mapAnsettelsesperiode(arbeidsforhold)
            )).toList();
    }

    private ArbeidsforholdDto.Ansettelsesperiode mapAnsettelsesperiode(no.nav.familie.inntektsmelding.integrasjoner.aareg.dto.ArbeidsforholdDto arbeidsforholdDto) {
        if (arbeidsforholdDto.ansettelsesperiode() == null) {
            return null;
        }
        var ansettelsesperiodeTom = arbeidsforholdDto.ansettelsesperiode().periode().tom() != null
                                    ? arbeidsforholdDto.ansettelsesperiode().periode().tom()
                                    : Tid.TIDENES_ENDE;

        return new ArbeidsforholdDto.Ansettelsesperiode(arbeidsforholdDto.ansettelsesperiode().periode().fom(), ansettelsesperiodeTom);
    }
}
