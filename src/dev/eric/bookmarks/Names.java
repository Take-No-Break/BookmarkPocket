package dev.eric.bookmarks;

import java.util.regex.*;
import java.util.Locale;

final class Names {
    static final Pattern ARTIST=Pattern.compile("^.+ \\(([1-9][0-9]{0,14})\\)$");
    static final Pattern IMAGE=Pattern.compile("^([1-9][0-9]{0,14}_p[0-9]+)(?: - .*?)?\\.(jpg|jpeg|gif|png|webp)$",Pattern.CASE_INSENSITIVE);
    static final Pattern TXT=Pattern.compile("^([1-9][0-9]{0,14})(?:_p0)?(?: - .*?)?\\.txt$",Pattern.CASE_INSENSITIVE);
    static String key(String name){
        Matcher image=IMAGE.matcher(name);
        if(image.matches())return image.group(1).toLowerCase(Locale.ROOT);
        Matcher txt=TXT.matcher(name);
        return txt.matches()?txt.group(1)+".txt":name;
    }
    // Leave room for the numeric ID, page index, extension and provider suffixes.
    static String safe(String raw,int limit,String fallback){
        String clean=raw.replaceAll("[\\p{Cc}\\p{Cf}/\\\\:*?\"<>|]","_").trim();
        int bytes=0,end=0;
        while(end<clean.length()){
            int cp=clean.codePointAt(end);
            bytes+=cp<128?1:cp<2048?2:cp<65536?3:4;
            if(bytes>limit)break;
            end+=Character.charCount(cp);
        }
        clean=clean.substring(0,end).replaceAll("[. ]+$","");
        return clean.isEmpty()?fallback:clean;
    }
    static String folder(String name,String user){
        if(!user.matches("[1-9][0-9]{0,14}"))return "Unknown artist/";
        return safe(name,112,"Artist")+" ("+user+")/";
    }
}
