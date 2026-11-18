package de.pfotenfreunde.breed;

/** Fellmuster, nach denen die Texturen gemalt werden. */
public enum Pattern {
    /** Einfarbig, Bauch etwas heller. */
    SOLID,
    /** Grundfarbe + weiße Brust, Schnauze, Blesse, Pfoten und Schwanzspitze. */
    BICOLOR,
    /** Dunkler Sattel auf dem Rücken, dunkle Schnauze (Schäferhund). */
    SADDLE,
    /** Dunkler Sattel, lohfarbene Seiten/Kopf, weiße Brust/Blesse/Pfoten (Beagle, Berner). */
    TRICOLOR,
    /** Dunkler Rücken, weiße Gesichtsmaske und Bauch (Husky). */
    MASK,
    /** Dunkle Grundfarbe mit lohfarbenen Abzeichen (Rottweiler, Dobermann). */
    POINTS,
    /** Weiß mit vielen kleinen dunklen Punkten (Dalmatiner). */
    SPOTS,
    /** Weiß mit großen unregelmäßigen Platten (Dogge, Bernhardiner, Jack Russell). */
    PATCHES,
    /** Helle Grundfarbe mit schwarzer Gesichtsmaske und Ohren (Mops, Boxer). */
    DARK_MASK,
    /** Gestromt: dunkle Streifen auf der Grundfarbe. */
    BRINDLE,
    /** Grundfarbe mit cremefarbener Unterseite, Wangen und Schnauze (Shiba). */
    URAJIRO,
    /** Blue Merle: grau-blau marmoriert mit schwarzen Flecken, weißen und kupfernen Abzeichen (Aussie). */
    MERLE
}
