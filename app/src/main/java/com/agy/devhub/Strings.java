package com.agy.devhub;

/**
 * Bilingual Arabic/English string helper.
 */
public final class Strings {

    private Strings() {
    }

    public static String t(boolean ar, String arabic, String english) {
        return ar ? arabic : english;
    }
}
