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

    @Test public void searchUsesTypedResultsAndRejectsForeignPagination() throws Exception {
        JSONObject tracks=page(item("Search result").put("type","track"),"https://api.spotify.com/v1/search?type=track&offset=10");
        SpotifyLibrary.Page result=SpotifyLibrary.parseSearch("track",new JSONObject().put("tracks",tracks));
        assertEquals("Search result",result.items.get(0).title);assertTrue(result.next.contains("offset=10"));
        assertEquals("",SpotifyLibrary.parseSearch("album",new JSONObject().put("albums",page(item("Album"),"https://api.spotify.com/v1/me/tracks"))).next);
    }
    @Test public void playlistItemsSupportCurrentAndLegacyWrapper() throws Exception {
        SpotifyLibrary.Item playlist=new SpotifyLibrary.Item("List","Owner","playlist",ID,"https://open.spotify.com/playlist/"+ID,"");
        JSONArray items=new JSONArray().put(new JSONObject().put("item",item("Current").put("type","track")))
            .put(new JSONObject().put("track",item("Legacy").put("type","track")))
            .put(new JSONObject().put("is_local",true).put("item",item("Local")))
            .put(new JSONObject().put("item",item("Podcast episode").put("type","episode")));
        String path="/v1/playlists/"+ID+"/items";
        SpotifyLibrary.Page r=SpotifyLibrary.parseDetail(playlist,new JSONObject().put("items",items).put("next","https://api.spotify.com"+path+"?offset=20"),path);
        assertEquals(3,r.items.size());assertEquals("Current",r.items.get(0).title);assertEquals("episode",r.items.get(2).type);assertTrue(r.next.endsWith("offset=20"));
    }
    @Test public void albumDetailUsesCoverIfTrackHasNone() throws Exception {
        SpotifyLibrary.Item album=new SpotifyLibrary.Item("Album","Artist","album",ID,"https://open.spotify.com/album/"+ID,"https://i.scdn.co/image/fixture");
        String path="/v1/albums/"+ID+"/tracks";
        SpotifyLibrary.Page r=SpotifyLibrary.parseDetail(album,page(item("Track"),"https://attack.invalid"+path),path);
        assertEquals(album.image,r.items.get(0).image);assertEquals("",r.next);
    }
    @Test public void explicitPlaybackBodyOnlyContainsOfficialUris() throws Exception {
        SpotifyLibrary.Item track=new SpotifyLibrary.Item("Track","Artist","track",ID,"","");
        assertEquals("spotify:track:"+ID,SpotifyLibrary.playbackBody(track).getJSONArray("uris").getString(0));
        SpotifyLibrary.Item album=new SpotifyLibrary.Item("Album","Artist","album",ID,"","");
        assertEquals("spotify:album:"+ID,SpotifyLibrary.playbackBody(album).getString("context_uri"));
        try{SpotifyLibrary.playbackBody(new SpotifyLibrary.Item("Invalid","","artist",ID,"",""));fail("must reject artist control");}catch(java.io.IOException expected){}
        try{SpotifyLibrary.playbackBody(new SpotifyLibrary.Item("Invalid","","track","invalid","",""));fail("must reject invalid track");}catch(java.io.IOException expected){}
    }
    @Test public void savedLibraryAcceptsItemWrapperAndValidPagination() throws Exception{
        JSONObject result=page(new JSONObject().put("item",item("Song").put("type","track")),"https://api.spotify.com/v1/me/tracks?offset=20");
        assertEquals("Song",SpotifyLibrary.parse(1,result).items.get(0).title);
        assertTrue(SpotifyLibrary.parse(1,result).next.endsWith("offset=20"));
    }
}
