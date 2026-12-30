package com.systechno.aeroify;

import java.util.*;
import java.util.regex.*;

/** Imports only colour values. Never executes theme CSS/JS, environment variables, or arbitrary code. */
public final class ThemeEngine {
    public static final class Palette {
        public final String name;
        public final int background, surface, accent, text, subtext;
        public Palette(String name, int background, int surface, int accent, int text, int subtext) {
            this.name = name;
            this.background = background | 0xff000000;
            this.surface = surface | 0xff000000;
            this.accent = accent | 0xff000000;
            this.text = readable(text | 0xff000000, this.background, this.surface);
            this.subtext = readable(subtext | 0xff000000, this.background, this.surface);
        }
    }

    public static final Palette AQUA = new Palette("Aero Lagoona · Aqua", 0x082a45, 0x0d3b55, 0x54dceb, 0xffffff, 0xdaf3ff);
    public static final Palette LIMA = new Palette("Aero Lagoona · Lima", 0x082a45, 0x0d3b55, 0xa6e64e, 0xffffff, 0xdaf3ff);
    public static final Palette MIDNIGHT = new Palette("Midnight", 0x111321, 0x22263d, 0xb3a8ff, 0xffffff, 0xd7d5ef);
    public static final Palette SUNSET = new Palette("Sunset", 0x331e31, 0x532a44, 0xffa66e, 0xffffff, 0xffd8d3);
    public static String hex(int c) { return String.format(Locale.ROOT,"#%06X", c & 0xffffff); }

    public static Integer parseColor(String value) {
        if (value == null) return null;
        String s = value.trim();
        if (s.matches("#?[0-9a-fA-F]{6}")) return (int)(0xff000000L | Long.parseLong(s.replace("#",""), 16));
        if (s.matches("#?[0-9a-fA-F]{3}")) {
            String v = s.replace("#","");
            return (int)(0xff000000L | Long.parseLong(""+v.charAt(0)+v.charAt(0)+v.charAt(1)+v.charAt(1)+v.charAt(2)+v.charAt(2),16));
        }
        if (s.matches("\\d{1,3}\\s*,\\s*\\d{1,3}\\s*,\\s*\\d{1,3}")) {
            String[] rgb = s.split(",");
            int r = Integer.parseInt(rgb[0].trim()), g = Integer.parseInt(rgb[1].trim()), b = Integer.parseInt(rgb[2].trim());
            if (r <= 255 && g <= 255 && b <= 255) return 0xff000000 | (r<<16) | (g<<8) | b;
        }
        return null;
    }
    public static double contrast(int a, int b) {
        double x = luminance(a), y = luminance(b);
        return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);
    }
    private static double luminance(int c) {
        return .2126*linear((c>>16)&255)+.7152*linear((c>>8)&255)+.0722*linear(c&255);
    }
    private static double linear(int c) { double x=c/255.0; return x<=.04045?x/12.92:Math.pow((x+.055)/1.055,2.4); }
    private static int readable(int f, int b, int s) {
        if (Math.min(contrast(f,b),contrast(f,s))>=4.5) return f;
        int w=0xffffffff,k=0xff101010;
        return Math.min(contrast(w,b),contrast(w,s))>=Math.min(contrast(k,b),contrast(k,s))?w:k;
    }
    public static int foreground(int c) { return contrast(0xff101010,c)>contrast(0xffffffff,c)?0xff101010:0xffffffff; }

    public static Map<String,Palette> parse(String source) {
        if (source == null || source.length() > 262144) throw new IllegalArgumentException("Archivo demasiado grande (máximo 256 KB)");
        Map<String,Map<String,Integer>> all = new LinkedHashMap<>();
        String current = "Importado";
        Map<String,Integer> active = new LinkedHashMap<>();
        all.put(current,active);
        Pattern section = Pattern.compile("^\\[([^\\]]{1,80})\\]$");
        Pattern entry = Pattern.compile("^([a-zA-Z0-9_-]+)\\s*=\\s*(.*?)\\s*$");
        for (String raw : source.split("\\r?\\n")) {
            String ln = raw.replace("\ufeff","").trim();
            Matcher sm = section.matcher(ln);
            if (sm.matches()) { current=sm.group(1).trim(); active=all.computeIfAbsent(current, n->new LinkedHashMap<>()); continue; }
            Matcher m=entry.matcher(ln);
            if (m.matches()) {
                String v=m.group(2).split(";",2)[0].trim();
                v=v.replaceFirst("\\s+#.*$","").trim();
                Integer c=parseColor(v);
                if(c!=null) active.put(m.group(1).toLowerCase(Locale.ROOT), c);
            }
        }
        // CSS custom properties are accepted, but neither selectors nor scripts are applied.
        Matcher css=Pattern.compile("--spice-([a-zA-Z0-9_-]+)\\s*:\\s*([^;{}]+)").matcher(source);
        Map<String,Integer> colors=all.computeIfAbsent("CSS",n->new LinkedHashMap<>());
        while(css.find()) { Integer v=parseColor(css.group(2)); if(v!=null) colors.put(css.group(1).toLowerCase(Locale.ROOT),v); }
        Map<String,Palette> result=new LinkedHashMap<>();
        for (Map.Entry<String,Map<String,Integer>> e: all.entrySet()) {
            Map<String,Integer> m=e.getValue();
            if(!m.containsKey("main") && !m.containsKey("card") && !m.containsKey("button") && !m.containsKey("text") && !m.containsKey("player")) continue;
            Palette p=new Palette(e.getKey(),m.getOrDefault("main",AQUA.background),m.getOrDefault("card",m.getOrDefault("main-elevated",m.getOrDefault("player",AQUA.surface))),m.getOrDefault("button",AQUA.accent),m.getOrDefault("text",AQUA.text),m.getOrDefault("subtext",AQUA.subtext));
            result.put(p.name,p);
        }
        if(result.isEmpty()) throw new IllegalArgumentException("No se encontraron colores compatibles de Spicetify");
        return result;
    }

    public static String export(Palette p) {
        return "[Aeroify]\nmain = "+hex(p.background).substring(1)+"\ncard = "+hex(p.surface).substring(1)+"\nplayer = "+hex(p.surface).substring(1)+"\nbutton = "+hex(p.accent).substring(1)+"\ntext = "+hex(p.text).substring(1)+"\nsubtext = "+hex(p.subtext).substring(1)+"\n";
    }
}
