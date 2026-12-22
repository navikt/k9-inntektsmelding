package no.nav.k9.inntektsmelding.imapi.inntektsmelding;

import java.util.UUID;

import no.nav.k9.inntektsmelding.felles.FeilInfo;
import no.nav.k9.inntektsmelding.felles.InntektsmeldingStatusDto;

public record SendRefusjonOmsorgspengerResponse(boolean success,
                                                UUID inntektsmeldingUuid,
                                                InntektsmeldingStatusDto status,
                                                FeilInfo feilinformasjon) {
}
