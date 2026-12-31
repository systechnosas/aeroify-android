package com.systechno.aeroify;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class SpotifyLibraryTest {
    private static final String ID="ABCDEFGHIJKLMNOPQRSTUV";
    private JSONObject item(String name) throws Exception {return new JSONObject().put("id",ID).put("name",name);}
    private JSONObject page(JSONObject value,String next) throws Exception {return new JSONObject().put("items",new JSONArray().put(value)).put("next",next).put("total",7);}
    @Test public void playlistOpenLinkAndPagination() throws Exception {
        JSONObject p=item("My playlist").put("owner",new JSONObject().put("display_name","User"));
        SpotifyLibrary.Page r=SpotifyLibrary.parse(0,page(p,"https://api.spotify.com/v1/me/playlists?offset=20"));
        assertEquals(1,r.items.size());assertEquals("My playlist",r.items.get(0).title);
        assertEquals("User",r.items.get(0).detail);assertEquals("https://open.spotify.com/playlist/"+ID,r.items.get(0).link);
        assertEquals(7,r.total);assertTrue(r.next.contains("offset=20"));
    }
    @Test public void likedTrackUsesAlbumImageAndArtist() throws Exception {
        JSONObject s=item("Saved track").put("artists",new JSONArray().put(new JSONObject().put("name","Singer")))
            .put("album",new JSONObject().put("images",new JSONArray().put(new JSONObject().put("url","https://i.scdn.co/image/fixture").put("width",300))));
        SpotifyLibrary.Page r=SpotifyLibrary.parse(1,page(new JSONObject().put("track",s),"https://example.org/not-spotify"));
        assertEquals("Singer",r.items.get(0).detail);assertEquals("track",r.items.get(0).type);
        assertEquals("https://i.scdn.co/image/fixture",r.items.get(0).image);assertEquals("",r.next);
    }
    @Test public void albumsArtistsShowsAndEmptyItems() throws Exception {
        assertEquals("album",SpotifyLibrary.parse(2,page(new JSONObject().put("album",item("Album")),"")).items.get(0).type);
        assertEquals("artist",SpotifyLibrary.parse(3,new JSONObject().put("artists",page(item("Artist"),""))).items.get(0).type);
        assertEquals("Podcast maker",SpotifyLibrary.parse(4,page(new JSONObject().put("show",item("Show").put("publisher","Podcast maker")),"")).items.get(0).detail);
        assertEquals(0,SpotifyLibrary.parse(1,new JSONObject().put("items",new JSONArray().put(JSONObject.NULL))).items.size());
    }
    @Test public void rejectInvalidIdsAndClientId() throws Exception {
        assertEquals(0,SpotifyLibrary.parse(0,page(new JSONObject().put("id","bad").put("name","bad"),"")).items.size());
        assertTrue(SpotifyLibrary.validClientId("0123456789abcdef0123456789abcdef"));assertFalse(SpotifyLibrary.validClientId("secret"));
    }
}
