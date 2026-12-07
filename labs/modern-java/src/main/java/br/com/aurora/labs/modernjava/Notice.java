package br.com.aurora.labs.modernjava;

/**
 * What a policyholder reports. Sealed: these three records are every kind of notice there is, so a switch over a
 * notice can be checked by the compiler.
 */
public sealed interface Notice {

    /** Cars hit each other: how many, and whether someone got hurt. */
    record Collision(int vehicles, boolean injured) implements Notice {

        public Collision {
            if (vehicles < 1) {
                throw new IllegalArgumentException("a collision has at least one vehicle, not " + vehicles);
            }
        }
    }

    /** The car was stolen, and maybe found again. */
    record Theft(boolean recovered) implements Notice {}

    /** A broken window, windshield or mirror. */
    record GlassDamage(String part) implements Notice {}

    /** The car stood in water: how high it came, in centimeters. */
    record Flood(int waterCm) implements Notice {}
}
