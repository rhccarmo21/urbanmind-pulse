package com.urbanmind.music;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.media.MediaMetadataRetriever;
import java.util.*;
import org.json.*;
final class MusicLibrary {
    static ArrayList<Track> load(Context c){ArrayList<Track> a=new ArrayList<>();try{JSONArray j=new JSONArray(c.getSharedPreferences("pulse",0).getString("tracks","[]"));for(int i=0;i<j.length();i++)a.add(Track.from(j.getJSONObject(i)));}catch(Exception ignored){}return a;}
    static void save(Context c,List<Track> tracks){JSONArray j=new JSONArray();for(Track t:tracks)j.put(t.json());c.getSharedPreferences("pulse",0).edit().putString("tracks",j.toString()).apply();}
    interface Progress {void update(int n);}
    static ArrayList<Track> scan(Context c,Uri tree,Progress p) throws Exception{
        ArrayList<Track> tracks=new ArrayList<>(); HashSet<String> seen=new HashSet<>(); ArrayDeque<String[]> queue=new ArrayDeque<>();
        queue.add(new String[]{DocumentsContract.getTreeDocumentId(tree),"Pasta selecionada"});
        ContentResolver r=c.getContentResolver();
        while(!queue.isEmpty()){
            String[] dir=queue.removeFirst();if(!seen.add(dir[0]))continue;
            Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,dir[0]);
            try(Cursor q=r.query(children,new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE},null,null,null)){
                if(q==null)continue;
                while(q.moveToNext()){
                    String id=q.getString(0), name=q.getString(1), mime=q.getString(2);if(name==null)name="Áudio";
                    if(DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)){queue.add(new String[]{id,name});continue;}
                    if(!((mime!=null&&mime.startsWith("audio/"))||name.toLowerCase(Locale.ROOT).matches(".*\\.(mp3|flac|wav|aac|m4a|ogg|opus|amr|wma|aiff)$")))continue;
                    Uri u=DocumentsContract.buildDocumentUriUsingTree(tree,id);String title=name.replaceFirst("\\.[^.]+$",""),artist="Artista desconhecido",album="Álbum desconhecido";long duration=0;
                    MediaMetadataRetriever m=new MediaMetadataRetriever();
                    try{m.setDataSource(c,u);title=val(m,MediaMetadataRetriever.METADATA_KEY_TITLE,title);artist=val(m,MediaMetadataRetriever.METADATA_KEY_ARTIST,artist);album=val(m,MediaMetadataRetriever.METADATA_KEY_ALBUM,album);duration=Long.parseLong(val(m,MediaMetadataRetriever.METADATA_KEY_DURATION,"0"));}catch(Exception ignored){}finally{try{m.release();}catch(Exception ignored){}}
                    tracks.add(new Track(u.toString(),title,artist,album,dir[1],duration));p.update(tracks.size());
                }
            }
        }
        tracks.sort(Comparator.comparing(t->t.title.toLowerCase(Locale.ROOT)));return tracks;
    }
    static String val(MediaMetadataRetriever m,int k,String fallback){String s=m.extractMetadata(k);return s==null||s.trim().isEmpty()?fallback:s;}
}
