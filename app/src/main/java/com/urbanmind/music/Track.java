package com.urbanmind.music;
import android.net.Uri;
import org.json.JSONObject;
final class Track {
    final String uri,title,artist,album,folder; final long duration;
    Track(String u,String t,String a,String b,String f,long d){uri=u;title=t;artist=a;album=b;folder=f;duration=d;}
    JSONObject json(){JSONObject o=new JSONObject();try{o.put("uri",uri);o.put("title",title);o.put("artist",artist);o.put("album",album);o.put("folder",folder);o.put("duration",duration);}catch(Exception ignored){}return o;}
    static Track from(JSONObject o){return new Track(o.optString("uri"),o.optString("title"),o.optString("artist"),o.optString("album"),o.optString("folder"),o.optLong("duration"));}
    Uri content(){return Uri.parse(uri);}
}
