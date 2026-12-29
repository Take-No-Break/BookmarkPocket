package dev.eric.bookmarks;

/** Both languages ship together. Changes are disabled while a transfer is running. */
final class Lang {
    static volatile boolean english;
    static String t(String ja,String en){return english?en:ja;}
}
