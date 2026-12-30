package com.systechno.aeroify;
public final class ThemeEngineTest {
    private static void check(boolean ok,String what) { if(!ok) throw new AssertionError(what); }
    public static void main(String[] args) {
        check(ThemeEngine.parseColor("#0F0")==0xff00ff00,"3 hex");
        check(ThemeEngine.parseColor("54DCEB")==0xff54dceb,"6 hex");
        check(ThemeEngine.parseColor("33, 45, 255")==0xff212dff,"rgb");
        check(ThemeEngine.parseColor("999,0,0")==null,"invalid rgb");
        check(ThemeEngine.parseColor("url(https://example.com)") == null,"no remote colors");
        var m=ThemeEngine.parse("[Aqua]\nmain = 082A45\ncard = 0D3B55\nbutton = 54DCEB\n[Lima]\nbutton = A6E64E\n");
        check(m.size()==2 && m.get("Lima").accent==0xffa6e64e,"multiple schemes");
        var css=ThemeEngine.parse(":root{--spice-main:#112233;--spice-button:#44FFAA;}");
        check(css.get("CSS").background==0xff112233,"css");
        var e=ThemeEngine.parse(ThemeEngine.export(ThemeEngine.AQUA)).get("Aeroify");
        check(e.accent==ThemeEngine.AQUA.accent,"export roundtrip");
        var light=ThemeEngine.parse("[Light]\nmain=FFFFFF\ncard=EEEEEE\ntext=FFFFFF").get("Light");
        check(ThemeEngine.contrast(light.text,light.background)>=4.5,"readability");
        try { ThemeEngine.parse("alert('x');"); throw new AssertionError("reject script"); } catch(IllegalArgumentException ok) {}
        System.out.println("ThemeEngine: 10 checks passed");
    }
}
