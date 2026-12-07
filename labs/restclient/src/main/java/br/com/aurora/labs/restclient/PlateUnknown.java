package br.com.aurora.labs.restclient;

/** The tow partner answered 404 for the plate. */
public class PlateUnknown extends RuntimeException {

    public PlateUnknown(String plate) {
        super("the tow partner does not know the plate " + plate);
    }
}
