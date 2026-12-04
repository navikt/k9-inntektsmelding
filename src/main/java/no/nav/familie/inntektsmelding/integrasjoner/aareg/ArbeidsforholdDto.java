package no.nav.familie.inntektsmelding.integrasjoner.aareg;

import java.time.LocalDate;

public record ArbeidsforholdDto(String organisasjonsnummer,
                                Ansettelsesperiode ansettelsesperiode) {

    public boolean erAktivIBedriftPåDato(String organisasjonsnummer, LocalDate dato) {
        return organisasjonsnummer.equals(this.organisasjonsnummer)
            && ansettelsesperiode != null
            && ansettelsesperiode.erAktivPåDato(dato);
    }

    public record Ansettelsesperiode (LocalDate fom,
                                      LocalDate tom) {

        public boolean erAktivPåDato(LocalDate dato) {
            if (fom == null) {
                return false;
            }
            return !dato.isBefore(fom) && (tom == null || !dato.isAfter(tom));
        }
    }
}
