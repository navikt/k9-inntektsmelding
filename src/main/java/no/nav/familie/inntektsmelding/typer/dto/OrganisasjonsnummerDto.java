package no.nav.familie.inntektsmelding.typer.dto;

import java.util.Objects;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import com.fasterxml.jackson.annotation.JsonValue;

public record OrganisasjonsnummerDto(
    @JsonValue @NotNull @Pattern(regexp = VALID_REGEXP, message = "orgnr ${validatedValue} har ikke gyldig verdi (pattern '{regexp}')") String orgnr) {
    private static final String VALID_REGEXP = "^\\d{9}$";

    @Override
    public boolean equals(Object obj) {
        if (obj == this) {
            return true;
        }
        if (obj == null || obj.getClass() != this.getClass()) {
            return false;
        }
        var that = (OrganisasjonsnummerDto) obj;
        return Objects.equals(this.orgnr, that.orgnr);
    }

    @Override
    public int hashCode() {
        return Objects.hash(orgnr);
    }

    @Override
    public String toString() {
        return "Organisasjonsnummer[" + "orgnr=" + masker(orgnr) + "]";
    }

    public static String masker(String orgnr) {
        if (orgnr == null) {
            return null;
        }
        if (orgnr.length() <= 4) {
            return "*".repeat(orgnr.length());
        }
        return "*".repeat(orgnr.length() - 4) + orgnr.substring(orgnr.length() - 4);
    }
}
