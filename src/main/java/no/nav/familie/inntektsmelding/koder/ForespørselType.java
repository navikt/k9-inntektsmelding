package no.nav.familie.inntektsmelding.koder;

import java.util.Set;

public enum ForespørselType {
    BESTILT_AV_FAGSYSTEM,
    BESTILT_AV_SAKSBEHANDLER,
    ARBEIDSGIVERINITIERT_NYANSATT,
    ARBEIDSGIVERINITIERT_UREGISTRERT,
    OMSORGSPENGER_REFUSJON;

    public static final Set<ForespørselType> ARBEIDSGIVERINITIERTE = Set.of(ARBEIDSGIVERINITIERT_NYANSATT, ARBEIDSGIVERINITIERT_UREGISTRERT);

    public boolean erArbeidsgiverinitiert() {
        return ARBEIDSGIVERINITIERTE.contains(this);
    }
}
