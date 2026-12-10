package no.nav.familie.inntektsmelding.utils;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Løpenummer tildeles ved INSERT, men raden blir synlig først ved COMMIT. Parallelle transaksjoner kan derfor gjøre et høyere
 * løpenummer synlig før et lavere. Ved henting med løpenummer som cursor brukes det første løpenummeret med opprettet tidspunkt
 * etter synlighetsgrensen som øvre grense. Den raden og alle etter den holdes tilbake, slik at transaksjoner med lavere
 * løpenummer rekker å fullføres før konsumenten kan passere dem. Grensen må være felles og ikke et filter per rad, fordi opprettet
 * tidspunkt (satt i Java før flush) ikke nødvendigvis øker med løpenummeret.
 */
public final class LoepenrSynlighet {

    public static final Duration LOEPENR_SYNLIGHETSMARGIN = Duration.ofSeconds(30);

    private LoepenrSynlighet() {
    }

    public static LocalDateTime synlighetsgrense() {
        return LocalDateTime.now().minus(LOEPENR_SYNLIGHETSMARGIN);
    }
}
