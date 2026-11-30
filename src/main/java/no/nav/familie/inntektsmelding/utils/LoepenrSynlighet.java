package no.nav.familie.inntektsmelding.utils;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Løpenummer tildeles ved INSERT, men raden blir synlig først ved COMMIT. Parallelle transaksjoner kan derfor gjøre et høyere
 * løpenummer synlig før et lavere. Ved henting med løpenummer som cursor holdes nylig opprettede rader tilbake, slik at
 * transaksjoner med lavere løpenummer rekker å fullføres før konsumenten kan passere dem.
 */
public final class LoepenrSynlighet {

    public static final Duration LOEPENR_SYNLIGHETSMARGIN = Duration.ofSeconds(30);

    private LoepenrSynlighet() {
    }

    public static LocalDateTime synlighetsgrense() {
        return LocalDateTime.now().minus(LOEPENR_SYNLIGHETSMARGIN);
    }
}
