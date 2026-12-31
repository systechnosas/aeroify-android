package com.systechno.aeroify;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.HttpsURLConnection;

/** Read-only optional Spotify library. Audio is never requested. */
final class SpotifyLibrary {
    static final String REDIRECT="com.systechno.aeroify://spotify-auth/callback";
    static final String DASHBOARD="https://developer.spotify.com/dashboard";
    private static final String TOKEN_URL="https://accounts.spotify.com/api/token";
    private static final String SCOPE="playlist-read-private playlist-read-collaborative user-library-read user-follow-read";
    private static final String KEY="aeroify.spotify.library.v1";
    static final String[] CATEGORIES={"Playlists","Me gusta","Álbumes","Artistas","Podcasts"};
    private static final String[] ENDPOINTS={"/v1/me/playlists?limit=20","/v1/me/tracks?limit=20","/v1/me/albums?limit=20","/v1/me/following?type=artist&limit=20","/v1/me/shows?limit=20"};
    private final SharedPreferences prefs;
    private String access="";
    private long expiry=0;
    private long blockedUntil=0;
    SpotifyLibrary(Context c){prefs=c.getApplicationContext().getSharedPreferences("spotify_library",Context.MODE_PRIVATE);}
    String clientId(){return prefs.getString("client_id","");}
    boolean connected(){return !prefs.getString("refresh","").isEmpty();}
    static boolean validClientId(String s){return s!=null&&s.matches("[a-fA-F0-9]{32}");}
    static boolean isCallback(Uri u){return u!=null&&"com.systechno.aeroify".equals(u.getScheme())&&"spotify-auth".equals(u.getHost())&&"/callback".equals(u.getPath())&&u.getPort()==-1;}
    String first(int category){return "https://api.spotify.com"+ENDPOINTS[category];}
    private static String random() {byte[] b=new byte[48];new SecureRandom().nextBytes(b);return Base64.encodeToString(b,Base64.URL_SAFE|Base64.NO_PADDING|Base64.NO_WRAP);}
    private static String challenge(String verifier)throws GeneralSecurityException{return Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)),Base64.URL_SAFE|Base64.NO_PADDING|Base64.NO_WRAP);}
    private static SecretKey key()throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(KEY))return (SecretKey)ks.getKey(KEY,null);
        KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }
    private static String seal(String value)throws Exception {
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());
        byte[] iv=c.getIV(), enc=c.doFinal(value.getBytes(StandardCharsets.UTF_8));
        return Base64.encodeToString(iv,Base64.NO_WRAP)+"."+Base64.encodeToString(enc,Base64.NO_WRAP);
    }
    private static String unseal(String value)throws Exception {
        String[] a=value.split("\\.",2);if(a.length!=2)throw new IOException("Sesión no disponible");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(a[0],Base64.NO_WRAP)));
        return new String(c.doFinal(Base64.decode(a[1],Base64.NO_WRAP)),StandardCharsets.UTF_8);
    }
    Uri begin(String id)throws Exception {
        if(!validClientId(id))throw new IOException("El Client ID debe tener 32 caracteres hexadecimales.");
        String v=random(), state=random();
        JSONObject pending=new JSONObject().put("verifier",v).put("state",state).put("id",id).put("time",System.currentTimeMillis());
        if(!prefs.edit().putString("pending",seal(pending.toString())).commit())throw new IOException("No se pudo guardar la solicitud de conexión.");
        return Uri.parse("https://accounts.spotify.com/authorize").buildUpon()
            .appendQueryParameter("client_id",id).appendQueryParameter("response_type","code")
            .appendQueryParameter("redirect_uri",REDIRECT).appendQueryParameter("scope",SCOPE)
            .appendQueryParameter("state",state).appendQueryParameter("code_challenge_method","S256")
            .appendQueryParameter("code_challenge",challenge(v)).build();
    }
    void finish(Uri u)throws Exception {
        if(!isCallback(u))throw new IOException("Respuesta de conexión inválida.");
        String encrypted=prefs.getString("pending","");
        if(encrypted.isEmpty())throw new IOException("Inicia una nueva conexión desde Aeroify.");
        JSONObject p=new JSONObject(unseal(encrypted)); String state=u.getQueryParameter("state");
        if(state==null||!MessageDigest.isEqual(state.getBytes(StandardCharsets.UTF_8),p.getString("state").getBytes(StandardCharsets.UTF_8))||System.currentTimeMillis()-p.getLong("time")>900000)
            throw new IOException("Solicitud caducada o respuesta no válida.");
        prefs.edit().remove("pending").commit();
        if(u.getQueryParameter("error")!=null)throw new IOException("No autorizaste la biblioteca.");
        String code=u.getQueryParameter("code");if(code==null||code.isEmpty())throw new IOException("No se recibió autorización.");
        String id=p.getString("id");
        JSONObject response=token(form("grant_type","authorization_code","code",code,"redirect_uri",REDIRECT,"client_id",id,"code_verifier",p.getString("verifier")));
        String refresh=response.optString("refresh_token","");
        if(refresh.isEmpty())throw new IOException("Spotify no devolvió una sesión renovable.");
        String newToken=response.getString("access_token");
        if(!prefs.edit().putString("client_id",id).putString("refresh",seal(refresh)).commit())throw new IOException("No se pudo guardar la conexión.");
        access=newToken;expiry=System.currentTimeMillis()+1000L*response.optInt("expires_in",3600);
    }
    void disconnect(){access="";expiry=0;blockedUntil=0;prefs.edit().remove("refresh").remove("pending").commit();}
    private String accessToken(boolean force)throws Exception {
        if(!force&&!access.isEmpty()&&expiry-System.currentTimeMillis()>60000)return access;
        String encrypted=prefs.getString("refresh","");
        if(encrypted.isEmpty())throw new IOException("Vincula tu cuenta de Spotify.");
        String refresh;
        try{refresh=unseal(encrypted);}catch(Exception e){disconnect();throw new IOException("Vuelve a vincular tu cuenta.");}
        JSONObject response;
        try{response=token(form("grant_type","refresh_token","refresh_token",refresh,"client_id",clientId()));}
        catch(HttpFailure e){if(e.status==400||e.status==401){disconnect();throw new IOException("La sesión caducó. Vincula tu cuenta de nuevo.");}throw e;}
        String next=response.optString("refresh_token","");
        if(!next.isEmpty()&&!prefs.edit().putString("refresh",seal(next)).commit())throw new IOException("No se pudo renovar la sesión.");
        access=response.getString("access_token");expiry=System.currentTimeMillis()+1000L*response.optInt("expires_in",3600);
        return access;
    }
    private static String form(String... kv)throws Exception {StringBuilder b=new StringBuilder();for(int i=0;i<kv.length;i+=2){if(i>0)b.append('&');b.append(URLEncoder.encode(kv[i],"UTF-8")).append('=').append(URLEncoder.encode(kv[i+1],"UTF-8"));}return b.toString();}
    private JSONObject token(String form)throws Exception{return request(TOKEN_URL,form,null);}
    private static final class HttpFailure extends IOException {final int status;final long retryMs;HttpFailure(int s,long retry,String message){super(message);status=s;retryMs=retry;}}
    private static byte[] bytes(InputStream in,int limit)throws IOException {
        if(in==null)throw new IOException("Respuesta vacía");
        try(InputStream src=in;ByteArrayOutputStream b=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=src.read(buf))!=-1){if(b.size()+n>limit)throw new IOException("Respuesta demasiado grande");b.write(buf,0,n);}return b.toByteArray();}
    }
    private static JSONObject request(String url,String body,String bearer)throws Exception {
        HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(15000);c.setRequestProperty("Accept","application/json");
        if(bearer!=null)c.setRequestProperty("Authorization","Bearer "+bearer);
        try{
            if(body!=null){c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/x-www-form-urlencoded");try(OutputStream o=c.getOutputStream()){o.write(body.getBytes(StandardCharsets.UTF_8));}}
            int status=c.getResponseCode();
            if(status!=200){String reason="";try{String raw=new String(bytes(c.getErrorStream(),32768),StandardCharsets.UTF_8);reason=raw.contains("QUOTA_EXCEEDED")?" · cuota agotada":"";}catch(Exception ignored){}
                long retry=30000;try{retry=Math.min(86400000L,Math.max(1000L,Long.parseLong(c.getHeaderField("Retry-After"))*1000));}catch(Exception ignored){}
                throw new HttpFailure(status,retry,status==403?"Spotify rechazó el acceso (403). Revisa permisos y usuarios autorizados en el Dashboard.":status==429?"Límite de solicitudes de Spotify"+reason+". Intenta más tarde.":status==400?"Spotify rechazó la solicitud. Revisa el Client ID y el redirect URI.":status==401?"Sesión de Spotify no válida.":"Spotify no está disponible ("+status+").");
            }
            return new JSONObject(new String(bytes(c.getInputStream(),2*1024*1024),StandardCharsets.UTF_8));
        }finally{c.disconnect();}
    }
    private static boolean apiUrl(String raw){
        try{URI u=new URI(raw);return "https".equals(u.getScheme())&&"api.spotify.com".equals(u.getHost())&&u.getPort()==-1&&u.getUserInfo()==null&&u.getFragment()==null&&Arrays.asList("/v1/me/playlists","/v1/me/tracks","/v1/me/albums","/v1/me/following","/v1/me/shows").contains(u.getPath());}catch(Exception e){return false;}
    }
    static final class Item {
        final String title,detail,type,id,link,image;
        Item(String t,String d,String k,String i,String l,String img){title=t;detail=d;type=k;id=i;link=l;image=img;}
    }
    static final class Page {
        final List<Item> items;final String next;final int total;
        Page(List<Item> i,String n,int t){items=Collections.unmodifiableList(i);next=n;total=t;}
    }
    Page fetch(int category,String raw)throws Exception {
        if(!apiUrl(raw))throw new IOException("Página de biblioteca no válida.");
        if(System.currentTimeMillis()<blockedUntil)throw new IOException("Spotify pidió esperar. Intenta más tarde.");
        JSONObject response;
        try{try{response=request(raw,null,accessToken(false));}
            catch(HttpFailure e){if(e.status!=401)throw e;response=request(raw,null,accessToken(true));}}
        catch(HttpFailure e){if(e.status==429)blockedUntil=System.currentTimeMillis()+e.retryMs;throw e;}
        return parse(category,response);
    }
    static Page parse(int cat,JSONObject response)throws JSONException {
        JSONObject box=cat==3?response.getJSONObject("artists"):response;
        JSONArray data=box.optJSONArray("items");if(data==null)throw new JSONException("items");
        ArrayList<Item> result=new ArrayList<>();
        for(int i=0;i<Math.min(20,data.length());i++){
            JSONObject obj=data.optJSONObject(i);if(obj==null)continue;
            JSONObject x=cat==1?obj.optJSONObject("track"):cat==2?obj.optJSONObject("album"):cat==4?obj.optJSONObject("show"):obj;
            if(x==null)continue;
            String name=x.optString("name",""),id=x.optString("id",""),kind=cat==0?"playlist":cat==1?"track":cat==2?"album":cat==3?"artist":"show";
            if(name.isEmpty()||!id.matches("[A-Za-z0-9]{22}"))continue;
            String detail=cat==0?owner(x):cat==3?"Artista":cat==4?x.optString("publisher","Podcast"):artists(x);
            JSONObject imageSource=cat==1?x.optJSONObject("album"):x;
            String link="https://open.spotify.com/"+kind+"/"+id;
            result.add(new Item(name,detail,kind,id,link,image(imageSource)));
        }
        String next=box.optString("next","");return new Page(result,apiUrl(next)?next:"",box.optInt("total",-1));
    }
    private static String owner(JSONObject x){JSONObject o=x.optJSONObject("owner");return o==null?"Playlist":o.optString("display_name","Playlist");}
    private static String artists(JSONObject x){JSONArray a=x.optJSONArray("artists");ArrayList<String> out=new ArrayList<>();if(a!=null)for(int n=0;n<Math.min(5,a.length());n++){JSONObject i=a.optJSONObject(n);if(i!=null&&!i.optString("name").isEmpty())out.add(i.optString("name"));}return String.join(", ",out);}
    private static String image(JSONObject x){JSONArray a=x==null?null:x.optJSONArray("images");if(a!=null&&!a.isNull(0)){JSONObject best=a.optJSONObject(0);for(int i=0;i<a.length();i++){JSONObject v=a.optJSONObject(i);if(v!=null&&v.optInt("width",0)>=180&&v.optInt("width",0)<=400){best=v;break;}}if(best!=null)return best.optString("url","");}return "";}
    static Bitmap artwork(String uri)throws Exception {
        URI u=new URI(uri);String h=u.getHost();
        if(!"https".equals(u.getScheme())||h==null||u.getUserInfo()!=null||u.getPort()!=-1||!(h.endsWith(".scdn.co")||h.endsWith(".spotifycdn.com")||h.endsWith(".spotifycdn.net")||h.endsWith(".spotify.com")))return null;
        HttpsURLConnection c=(HttpsURLConnection)u.toURL().openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(5000);c.setReadTimeout(6000);
        try{if(c.getResponseCode()!=200)return null;byte[] b=bytes(c.getInputStream(),2*1024*1024);BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(b,0,b.length,o);if(o.outWidth<1||o.outHeight<1||o.outWidth>6000||o.outHeight>6000)return null;o.inJustDecodeBounds=false;o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>500)o.inSampleSize*=2;return BitmapFactory.decodeByteArray(b,0,b.length,o);}finally{c.disconnect();}
    }
}
