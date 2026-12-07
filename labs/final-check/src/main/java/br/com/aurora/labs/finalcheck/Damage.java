package br.com.aurora.labs.finalcheck;

/** What happened to the car: only these three kinds, so a switch over them needs no default. */
public sealed interface Damage {

    record Glass(boolean windshield) implements Damage {}

    record Collision(int estimateInReais) implements Damage {}

    record Theft() implements Damage {}
}
